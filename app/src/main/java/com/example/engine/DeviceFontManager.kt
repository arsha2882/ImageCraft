package com.example.engine

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.FontStyle
import android.graphics.fonts.SystemFonts
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.example.model.EditorFont
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class FontChoice(
    val id: String,
    val label: String,
    val category: String,
    val isDeviceFont: Boolean,
    val isImportedFont: Boolean = false,
    val bundledFont: EditorFont? = null,
    val deviceFontPath: String? = null
)

data class FontImportResult(
    val imported: List<FontChoice>,
    val skippedCount: Int,
    val errorMessage: String? = null
)

object DeviceFontManager {

    private const val PREFS_NAME = "imagecraft_fonts_prefs"
    private const val KEY_FAVORITES = "favorite_font_ids"
    private const val KEY_IMPORTED = "imported_fonts_json"
    private const val IMPORTED_DIR_NAME = "imported_fonts"
    private const val MAX_FONT_BYTES = 25L * 1024L * 1024L // 25 MB safety cap per font file

    private val SUPPORTED_EXTENSIONS = setOf("ttf", "otf", "ttc")

    private var appContext: Context? = null
    private val cachedDeviceFonts = mutableListOf<FontChoice>()
    private var deviceFontsLoaded = false
    private val typefaceCache = ConcurrentHashMap<String, Typeface>()

    private val _favoriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteIds: StateFlow<Set<String>> = _favoriteIds.asStateFlow()

    private val _importedFonts = MutableStateFlow<List<FontChoice>>(emptyList())
    val importedFonts: StateFlow<List<FontChoice>> = _importedFonts.asStateFlow()

    private val weightSuffixRegex = Regex(
        pattern = "[-_](Regular|Normal|Book|Roman|Medium|SemiBold|Semibold|DemiBold|Bold|ExtraBold|UltraBold|Black|Heavy|Light|ExtraLight|UltraLight|Thin|Hairline|Italic|Oblique|BoldItalic|MediumItalic|LightItalic|VF|Variable|Static|UI|Display|Text|Core|Subheadline|Headline|Compact)+$",
        option = RegexOption.IGNORE_CASE
    )
    private val camelSplitRegex = Regex("(?<=[a-z])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])")
    private val multiSpaceRegex = Regex("\\s+")

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedFavs = prefs.getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()
        _favoriteIds.value = savedFavs
        _importedFonts.value = loadImportedFontsFromPrefs(prefs)
    }

    fun buildFontId(bundledFont: EditorFont, customFontPath: String?): String {
        if (customFontPath.isNullOrBlank()) return "studio:${bundledFont.name}"
        val matchedImported = _importedFonts.value.firstOrNull { it.deviceFontPath == customFontPath }
        return matchedImported?.id ?: "device:$customFontPath"
    }

    fun isFavorite(fontId: String): Boolean = _favoriteIds.value.contains(fontId)

    fun toggleFavorite(fontId: String) {
        val current = _favoriteIds.value
        val next = if (current.contains(fontId)) current - fontId else current + fontId
        _favoriteIds.value = next
        appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            ?.edit()
            ?.putStringSet(KEY_FAVORITES, next)
            ?.apply()
    }

    /**
     * Copies user-selected font URIs (.ttf, .otf, .ttc) into app-private storage, validates
     * each font with Android Typeface, persists metadata, and returns the import summary.
     */
    fun importFontsFromUris(context: Context, uris: List<Uri>): FontImportResult {
        init(context)
        val ctx = context.applicationContext
        val importedDir = File(ctx.filesDir, IMPORTED_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
        val resolver = ctx.contentResolver
        val existingList = _importedFonts.value.toMutableList()
        val added = mutableListOf<FontChoice>()
        var skipped = 0
        var lastError: String? = null

        for (uri in uris) {
            try {
                val displayName = resolveDisplayName(ctx, uri) ?: "CustomFont_${System.currentTimeMillis()}.ttf"
                val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
                if (ext !in SUPPORTED_EXTENSIONS) {
                    skipped++
                    lastError = "Unsupported file type \".${ext.ifBlank { "?" }}\" — use .ttf, .otf, or .ttc"
                    continue
                }

                val rawBase = displayName.substringBeforeLast('.')
                val safeBase = rawBase.replace(Regex("[^a-zA-Z0-9_-]"), "_").trim('_').ifBlank { "CustomFont" }
                val uniqueName = resolveUniqueFileName(importedDir, safeBase, ext)
                val destFile = File(importedDir, uniqueName)

                // Guard against path traversal
                if (!destFile.canonicalPath.startsWith(importedDir.canonicalPath)) {
                    skipped++
                    lastError = "Invalid font filename"
                    continue
                }

                var bytesCopied = 0L
                val copyOk = resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            bytesCopied += read
                            if (bytesCopied > MAX_FONT_BYTES) {
                                throw IllegalStateException("Font file exceeds 25 MB limit")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                    true
                } ?: false

                if (!copyOk || !destFile.exists() || destFile.length() == 0L) {
                    destFile.delete()
                    skipped++
                    lastError = "Could not read selected font file"
                    continue
                }

                // Validate that Android can actually render this font
                val testTypeface = runCatching { Typeface.createFromFile(destFile) }.getOrNull()
                if (testTypeface == null || testTypeface == Typeface.DEFAULT) {
                    // Note: Android sometimes returns Typeface.DEFAULT for corrupted font files
                    if (testTypeface == null) {
                        destFile.delete()
                        skipped++
                        lastError = "\"$displayName\" is not a valid supported font"
                        continue
                    }
                }

                typefaceCache[destFile.absolutePath] = testTypeface
                val label = prettifyFontName(rawBase).ifBlank { safeBase }
                val choice = FontChoice(
                    id = "imported:${destFile.absolutePath}",
                    label = label,
                    category = "Imported",
                    isDeviceFont = false,
                    isImportedFont = true,
                    deviceFontPath = destFile.absolutePath
                )

                // Avoid duplicate exact path
                existingList.removeAll { it.deviceFontPath == choice.deviceFontPath }
                existingList.add(0, choice)
                added.add(choice)
            } catch (e: Exception) {
                skipped++
                lastError = e.localizedMessage ?: "Failed to import font"
            }
        }

        if (added.isNotEmpty()) {
            val sorted = existingList.sortedBy { it.label.lowercase(Locale.US) }
            _importedFonts.value = sorted
            saveImportedFontsToPrefs(ctx, sorted)
        }

        return FontImportResult(
            imported = added,
            skippedCount = skipped,
            errorMessage = if (added.isEmpty()) lastError else null
        )
    }

    fun deleteImportedFont(context: Context, font: FontChoice) {
        if (!font.isImportedFont || font.deviceFontPath.isNullOrBlank()) return
        init(context)
        val ctx = context.applicationContext
        val path = font.deviceFontPath
        runCatching {
            val file = File(path)
            val importedDir = File(ctx.filesDir, IMPORTED_DIR_NAME)
            if (file.exists() && file.canonicalPath.startsWith(importedDir.canonicalPath)) {
                file.delete()
            }
        }
        typefaceCache.remove(path)

        val updated = _importedFonts.value.filterNot { it.id == font.id }
        _importedFonts.value = updated
        saveImportedFontsToPrefs(ctx, updated)

        if (_favoriteIds.value.contains(font.id)) {
            toggleFavorite(font.id)
        }
    }

    /**
     * Returns bundled studio fonts, imported custom fonts, and deduplicated installed Android system fonts.
     * Safe on API 24–37 with zero runtime permissions.
     */
    fun getAllFonts(): List<FontChoice> {
        val studio = EditorFont.entries.map { ef ->
            FontChoice(
                id = "studio:${ef.name}",
                label = ef.label,
                category = ef.category,
                isDeviceFont = false,
                isImportedFont = false,
                bundledFont = ef
            )
        }
        return studio + _importedFonts.value + getDeviceFonts()
    }

    fun getStudioFonts(): List<FontChoice> = EditorFont.entries.map { ef ->
        FontChoice(
            id = "studio:${ef.name}",
            label = ef.label,
            category = ef.category,
            isDeviceFont = false,
            isImportedFont = false,
            bundledFont = ef
        )
    }

    @Synchronized
    fun getDeviceFonts(): List<FontChoice> {
        if (deviceFontsLoaded) return cachedDeviceFonts.toList()
        deviceFontsLoaded = true

        val candidates = mutableListOf<Candidate>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                for (font in SystemFonts.getAvailableFonts()) {
                    val file = font.file ?: continue
                    if (!file.exists() || !file.canRead()) continue
                    val ext = file.extension.lowercase(Locale.US)
                    if (ext !in SUPPORTED_EXTENSIONS) continue
                    val style = font.style
                    val isItalic = style.slant == FontStyle.FONT_SLANT_ITALIC
                    val weight = style.weight
                    val score = stylePreferenceScore(weight, isItalic, file.name)
                    val label = prettifyFontName(file.nameWithoutExtension)
                    if (label.length >= 2 && !shouldSkipFont(file.nameWithoutExtension)) {
                        candidates.add(Candidate(label, file.absolutePath, score, classifyFont(label)))
                    }
                }
            }
        }

        val dirs = listOf(
            "/system/fonts",
            "/product/fonts",
            "/system_ext/fonts",
            "/system/product/fonts",
            "/vendor/fonts"
        )
        for (dirPath in dirs) {
            val dir = File(dirPath)
            if (!dir.exists() || !dir.isDirectory) continue
            val files = runCatching { dir.listFiles() }.getOrNull() ?: continue
            for (file in files) {
                if (!file.isFile || !file.canRead()) continue
                val ext = file.extension.lowercase(Locale.US)
                if (ext !in SUPPORTED_EXTENSIONS) continue
                val raw = file.nameWithoutExtension
                if (shouldSkipFont(raw)) continue
                val label = prettifyFontName(raw)
                if (label.length < 2) continue
                val score = filenamePreferenceScore(raw)
                candidates.add(Candidate(label, file.absolutePath, score, classifyFont(label)))
            }
        }

        val bestByLabel = LinkedHashMap<String, Candidate>()
        for (c in candidates) {
            val key = c.label.lowercase(Locale.US)
            val existing = bestByLabel[key]
            if (existing == null || c.score < existing.score) {
                bestByLabel[key] = c
            }
        }

        val sorted = bestByLabel.values
            .sortedBy { it.label.lowercase(Locale.US) }
            .map { c ->
                FontChoice(
                    id = "device:${c.path}",
                    label = c.label,
                    category = c.category,
                    isDeviceFont = true,
                    isImportedFont = false,
                    deviceFontPath = c.path
                )
            }

        cachedDeviceFonts.clear()
        cachedDeviceFonts.addAll(sorted)
        return cachedDeviceFonts.toList()
    }

    fun loadTypeface(path: String?): Typeface? {
        if (path.isNullOrBlank()) return null
        typefaceCache[path]?.let { return it }
        return runCatching {
            val file = File(path)
            if (!file.exists() || !file.canRead()) return null
            Typeface.createFromFile(file)
        }.getOrNull()?.also { tf ->
            typefaceCache[path] = tf
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun resolveUniqueFileName(dir: File, safeBase: String, ext: String): String {
        var candidate = "$safeBase.$ext"
        var index = 1
        while (File(dir, candidate).exists() && index < 200) {
            candidate = "${safeBase}_$index.$ext"
            index++
        }
        return candidate
    }

    private fun loadImportedFontsFromPrefs(prefs: android.content.SharedPreferences): List<FontChoice> {
        val raw = prefs.getString(KEY_IMPORTED, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val result = mutableListOf<FontChoice>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val path = obj.optString("path", "")
                if (path.isBlank() || !File(path).exists()) continue
                val label = obj.optString("label", "Custom Font")
                result.add(
                    FontChoice(
                        id = "imported:$path",
                        label = label,
                        category = "Imported",
                        isDeviceFont = false,
                        isImportedFont = true,
                        deviceFontPath = path
                    )
                )
            }
            result.sortedBy { it.label.lowercase(Locale.US) }
        }.getOrDefault(emptyList())
    }

    private fun saveImportedFontsToPrefs(context: Context, fonts: List<FontChoice>) {
        val arr = JSONArray()
        for (f in fonts) {
            val path = f.deviceFontPath ?: continue
            arr.put(
                JSONObject().apply {
                    put("label", f.label)
                    put("path", path)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_IMPORTED, arr.toString())
            .apply()
    }

    private data class Candidate(
        val label: String,
        val path: String,
        val score: Int,
        val category: String
    )

    private fun shouldSkipFont(rawName: String): Boolean {
        val lower = rawName.lowercase(Locale.US)
        if (lower.contains("emoji")) return true
        if (lower.contains("fallback") || lower.contains("lastresort")) return true
        if (lower.startsWith("clock")) return true
        if (lower.startsWith("androidclock")) return true
        return false
    }

    private fun prettifyFontName(rawName: String): String {
        var name = rawName
        repeat(4) {
            val stripped = name.replace(weightSuffixRegex, "")
            if (stripped == name) return@repeat
            name = stripped
        }
        name = name.replace('_', ' ').replace('-', ' ')
        name = name.replace(camelSplitRegex, " ")
        name = name.replace(multiSpaceRegex, " ").trim()
        return name.ifBlank { rawName }
    }

    private fun stylePreferenceScore(weight: Int, isItalic: Boolean, fileName: String): Int {
        var score = kotlin.math.abs(weight - 400)
        if (isItalic) score += 500
        val lower = fileName.lowercase(Locale.US)
        if (lower.contains("regular")) score -= 40
        if (lower.contains("bold") || lower.contains("black") || lower.contains("thin")) score += 80
        return score
    }

    private fun filenamePreferenceScore(rawName: String): Int {
        val lower = rawName.lowercase(Locale.US)
        var score = 100
        when {
            lower.endsWith("-regular") || lower.endsWith("_regular") -> score = 10
            lower.endsWith("-medium") -> score = 60
            lower.endsWith("-book") || lower.endsWith("-roman") -> score = 25
            !lower.contains("-") && !lower.contains("_") -> score = 20
        }
        if (lower.contains("italic") || lower.contains("oblique")) score += 500
        if (lower.contains("bold") || lower.contains("black") || lower.contains("heavy")) score += 120
        if (lower.contains("thin") || lower.contains("hairline") || lower.contains("light")) score += 100
        return score
    }

    private fun classifyFont(label: String): String {
        val lower = label.lowercase(Locale.US)
        return when {
            lower.contains("mono") || lower.contains("courier") || lower.contains("code") -> "Mono"
            lower.contains("serif") || lower.contains("georgia") || lower.contains("times") || lower.contains("garamond") -> "Serif"
            lower.contains("script") || lower.contains("hand") || lower.contains("cursive") || lower.contains("coming") || lower.contains("dancing") -> "Script"
            lower.contains("condensed") || lower.contains("narrow") -> "Condensed"
            lower.contains("display") || lower.contains("poster") || lower.contains("impact") -> "Display"
            else -> "System"
        }
    }
}

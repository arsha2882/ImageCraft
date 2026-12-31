package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.engine.CanvasCompositor
import com.example.model.DocumentState
import com.example.model.EditorFont
import com.example.model.ExportFormat
import com.example.model.ExportScale
import com.example.model.LayerAdjustments
import com.example.model.LayerBlendMode
import com.example.model.LayerEffects
import com.example.model.LayerItem
import com.example.model.LayerType
import com.example.model.ShapeType
import com.example.model.TextAlignMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

class ProjectRepository(
    private val context: Context,
    private val projectDao: ProjectDao
) {
    val recentProjects: Flow<List<ProjectEntity>> = projectDao.observeAllProjects()

    private val projectsRoot: File
        get() = File(context.filesDir, "projects").apply { if (!exists()) mkdirs() }

    suspend fun saveProject(document: DocumentState): ProjectEntity = withContext(Dispatchers.IO) {
        val projectDir = File(projectsRoot, document.id).apply {
            if (!exists()) mkdirs()
        }
        val layersArray = JSONArray()

        // Clean stale layer pngs
        val keepFiles = mutableSetOf("thumbnail.png", "manifest.json")

        document.layers.forEachIndexed { index, layer ->
            val obj = JSONObject().apply {
                put("id", layer.id)
                put("name", layer.name)
                put("type", layer.type.name)
                put("visible", layer.visible)
                put("locked", layer.locked)
                put("opacity", layer.opacity.toDouble())
                put("blendMode", layer.blendMode.name)
                put("offsetX", layer.offsetX.toDouble())
                put("offsetY", layer.offsetY.toDouble())
                put("scale", layer.scale.toDouble())
                put("rotationDeg", layer.rotationDeg.toDouble())
                put("flipX", layer.flipX)
                put("flipY", layer.flipY)
                put("adjustments", JSONObject().apply {
                    put("brightness", layer.adjustments.brightness.toDouble())
                    put("contrast", layer.adjustments.contrast.toDouble())
                    put("saturation", layer.adjustments.saturation.toDouble())
                    put("exposure", layer.adjustments.exposure.toDouble())
                    put("hue", layer.adjustments.hue.toDouble())
                    put("warmth", layer.adjustments.warmth.toDouble())
                    put("grayscale", layer.adjustments.grayscale)
                    put("sepia", layer.adjustments.sepia)
                    put("invert", layer.adjustments.invert)
                })
                put("effects", JSONObject().apply {
                    put("shadowEnabled", layer.effects.shadowEnabled)
                    put("shadowColor", layer.effects.shadowColor)
                    put("shadowOpacity", layer.effects.shadowOpacity.toDouble())
                    put("shadowBlur", layer.effects.shadowBlur.toDouble())
                    put("shadowOffsetX", layer.effects.shadowOffsetX.toDouble())
                    put("shadowOffsetY", layer.effects.shadowOffsetY.toDouble())
                    put("borderEnabled", layer.effects.borderEnabled)
                    put("borderColor", layer.effects.borderColor)
                    put("borderWidth", layer.effects.borderWidth.toDouble())
                    put("borderOpacity", layer.effects.borderOpacity.toDouble())
                    put("bevelEnabled", layer.effects.bevelEnabled)
                    put("bevelDepth", layer.effects.bevelDepth.toDouble())
                    put("bevelStrength", layer.effects.bevelStrength.toDouble())
                })
                put("text", layer.text)
                put("textSize", layer.textSize.toDouble())
                put("textColor", layer.textColor)
                put("textBold", layer.textBold)
                put("textItalic", layer.textItalic)
                put("textAlign", layer.textAlign.name)
                put("textShadow", layer.textShadow)
                put("textFont", layer.textFont.name)
                put("customFontPath", layer.customFontPath ?: "")
                put("customFontLabel", layer.customFontLabel ?: "")
                put("shapeType", layer.shapeType.name)
                put("shapeWidth", layer.shapeWidth.toDouble())
                put("shapeHeight", layer.shapeHeight.toDouble())
                put("shapeFillColor", layer.shapeFillColor)
                put("shapeStrokeColor", layer.shapeStrokeColor)
                put("shapeStrokeWidth", layer.shapeStrokeWidth.toDouble())
                put("shapeFilled", layer.shapeFilled)
                put("shapeStroked", layer.shapeStroked)
            }

            if (layer.type == LayerType.RASTER && layer.bitmap != null && !layer.bitmap.isRecycled) {
                val fileName = "layer_${index}_${layer.id.take(8)}.png"
                keepFiles.add(fileName)
                val outFile = File(projectDir, fileName)
                FileOutputStream(outFile).use { stream ->
                    layer.bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
                obj.put("bitmapFile", fileName)
            }

            layersArray.put(obj)
        }

        projectDir.listFiles()?.forEach { file ->
            if (file.name !in keepFiles) file.delete()
        }

        val now = System.currentTimeMillis()
        val manifest = JSONObject().apply {
            put("id", document.id)
            put("title", document.title)
            put("width", document.width)
            put("height", document.height)
            put("activeLayerId", document.activeLayerId ?: "")
            put("updatedAt", now)
            put("layers", layersArray)
        }

        val manifestFile = File(projectDir, "manifest.json")
        manifestFile.writeText(manifest.toString())

        // Render compact thumbnail
        val thumbScale = (360f / maxOf(document.width, document.height).coerceAtLeast(1)).coerceAtMost(1f)
        val thumbBmp = CanvasCompositor.flattenDocument(
            document = document,
            scale = thumbScale,
            backgroundColor = Color.rgb(24, 27, 33)
        )
        val thumbFile = File(projectDir, "thumbnail.png")
        FileOutputStream(thumbFile).use { stream ->
            thumbBmp.compress(Bitmap.CompressFormat.PNG, 90, stream)
        }
        thumbBmp.recycle()

        val entity = ProjectEntity(
            id = document.id,
            title = document.title,
            width = document.width,
            height = document.height,
            layerCount = document.layers.size,
            thumbnailPath = thumbFile.absolutePath,
            manifestPath = manifestFile.absolutePath,
            updatedAt = now
        )
        projectDao.upsertProject(entity)
        entity
    }

    suspend fun loadProject(projectId: String): DocumentState? = withContext(Dispatchers.IO) {
        val projectDir = File(projectsRoot, projectId)
        val manifestFile = File(projectDir, "manifest.json")
        if (!manifestFile.exists()) return@withContext null

        return@withContext try {
            val json = JSONObject(manifestFile.readText())
            val width = json.getInt("width")
            val height = json.getInt("height")
            val layersArr = json.getJSONArray("layers")
            val layers = mutableListOf<LayerItem>()

            for (i in 0 until layersArr.length()) {
                val obj = layersArr.getJSONObject(i)
                val type = runCatching { LayerType.valueOf(obj.getString("type")) }.getOrDefault(LayerType.RASTER)
                val bitmapFile = obj.optString("bitmapFile", "")
                val bitmap = if (type == LayerType.RASTER && bitmapFile.isNotEmpty()) {
                    val f = File(projectDir, bitmapFile)
                    if (f.exists()) {
                        BitmapFactory.decodeFile(f.absolutePath)?.copy(Bitmap.Config.ARGB_8888, true)
                    } else null
                } else null

                val adjObj = obj.optJSONObject("adjustments")
                val adjustments = if (adjObj != null) {
                    LayerAdjustments(
                        brightness = adjObj.optDouble("brightness", 0.0).toFloat(),
                        contrast = adjObj.optDouble("contrast", 1.0).toFloat(),
                        saturation = adjObj.optDouble("saturation", 1.0).toFloat(),
                        exposure = adjObj.optDouble("exposure", 0.0).toFloat(),
                        hue = adjObj.optDouble("hue", 0.0).toFloat(),
                        warmth = adjObj.optDouble("warmth", 0.0).toFloat(),
                        grayscale = adjObj.optBoolean("grayscale", false),
                        sepia = adjObj.optBoolean("sepia", false),
                        invert = adjObj.optBoolean("invert", false)
                    )
                } else LayerAdjustments()

                val fxObj = obj.optJSONObject("effects")
                val effects = if (fxObj != null) {
                    LayerEffects(
                        shadowEnabled = fxObj.optBoolean("shadowEnabled", false),
                        shadowColor = fxObj.optInt("shadowColor", Color.BLACK),
                        shadowOpacity = fxObj.optDouble("shadowOpacity", 0.65).toFloat(),
                        shadowBlur = fxObj.optDouble("shadowBlur", 16.0).toFloat(),
                        shadowOffsetX = fxObj.optDouble("shadowOffsetX", 8.0).toFloat(),
                        shadowOffsetY = fxObj.optDouble("shadowOffsetY", 10.0).toFloat(),
                        borderEnabled = fxObj.optBoolean("borderEnabled", false),
                        borderColor = fxObj.optInt("borderColor", Color.WHITE),
                        borderWidth = fxObj.optDouble("borderWidth", 6.0).toFloat(),
                        borderOpacity = fxObj.optDouble("borderOpacity", 1.0).toFloat(),
                        bevelEnabled = fxObj.optBoolean("bevelEnabled", false),
                        bevelDepth = fxObj.optDouble("bevelDepth", 6.0).toFloat(),
                        bevelStrength = fxObj.optDouble("bevelStrength", 0.7).toFloat()
                    )
                } else LayerEffects()

                layers.add(
                    LayerItem(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        type = type,
                        visible = obj.optBoolean("visible", true),
                        locked = obj.optBoolean("locked", false),
                        opacity = obj.optDouble("opacity", 1.0).toFloat(),
                        blendMode = runCatching { LayerBlendMode.valueOf(obj.optString("blendMode", "NORMAL")) }
                            .getOrDefault(LayerBlendMode.NORMAL),
                        offsetX = obj.optDouble("offsetX", 0.0).toFloat(),
                        offsetY = obj.optDouble("offsetY", 0.0).toFloat(),
                        scale = obj.optDouble("scale", 1.0).toFloat(),
                        rotationDeg = obj.optDouble("rotationDeg", 0.0).toFloat(),
                        flipX = obj.optBoolean("flipX", false),
                        flipY = obj.optBoolean("flipY", false),
                        adjustments = adjustments,
                        effects = effects,
                        bitmap = bitmap,
                        text = obj.optString("text", "Text"),
                        textSize = obj.optDouble("textSize", 72.0).toFloat(),
                        textColor = obj.optInt("textColor", Color.WHITE),
                        textBold = obj.optBoolean("textBold", true),
                        textItalic = obj.optBoolean("textItalic", false),
                        textAlign = runCatching { TextAlignMode.valueOf(obj.optString("textAlign", "CENTER")) }
                            .getOrDefault(TextAlignMode.CENTER),
                        textShadow = obj.optBoolean("textShadow", true),
                        textFont = runCatching {
                            EditorFont.valueOf(obj.optString("textFont", EditorFont.SPACE_GROTESK.name))
                        }.getOrDefault(EditorFont.SPACE_GROTESK),
                        customFontPath = obj.optString("customFontPath", "").ifBlank { null },
                        customFontLabel = obj.optString("customFontLabel", "").ifBlank { null },
                        shapeType = runCatching { ShapeType.valueOf(obj.optString("shapeType", "ROUNDED_RECT")) }
                            .getOrDefault(ShapeType.ROUNDED_RECT),
                        shapeWidth = obj.optDouble("shapeWidth", 320.0).toFloat(),
                        shapeHeight = obj.optDouble("shapeHeight", 220.0).toFloat(),
                        shapeFillColor = obj.optInt("shapeFillColor", 0xFF14B88A.toInt()),
                        shapeStrokeColor = obj.optInt("shapeStrokeColor", Color.WHITE),
                        shapeStrokeWidth = obj.optDouble("shapeStrokeWidth", 8.0).toFloat(),
                        shapeFilled = obj.optBoolean("shapeFilled", true),
                        shapeStroked = obj.optBoolean("shapeStroked", false)
                    )
                )
            }

            val activeId = json.optString("activeLayerId", "").ifEmpty { layers.lastOrNull()?.id }
            DocumentState(
                id = json.getString("id"),
                title = json.getString("title"),
                width = width,
                height = height,
                layers = layers,
                activeLayerId = activeId,
                thumbnailPath = File(projectDir, "thumbnail.png").absolutePath,
                updatedAt = json.optLong("updatedAt", System.currentTimeMillis())
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun deleteProject(projectId: String) = withContext(Dispatchers.IO) {
        projectDao.deleteProjectById(projectId)
        val projectDir = File(projectsRoot, projectId)
        if (projectDir.exists()) projectDir.deleteRecursively()
    }

    suspend fun exportToGallery(
        document: DocumentState,
        format: ExportFormat,
        scale: ExportScale,
        quality: Int
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val bg = if (format == ExportFormat.JPEG) Color.WHITE else Color.TRANSPARENT
            val bmp = CanvasCompositor.flattenDocument(document, scale.factor, bg)
            val safeName = document.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "ImageCraft" }
            val fileName = "${safeName}_${System.currentTimeMillis()}.${format.ext}"

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ImageCraft")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Could not create MediaStore entry"))

            resolver.openOutputStream(uri)?.use { stream ->
                val compressFormat = when (format) {
                    ExportFormat.PNG -> Bitmap.CompressFormat.PNG
                    ExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
                    ExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                }
                bmp.compress(compressFormat, quality.coerceIn(10, 100), stream)
            }
            bmp.recycle()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }

            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createShareIntent(
        document: DocumentState,
        format: ExportFormat,
        scale: ExportScale,
        quality: Int
    ): Result<Intent> = withContext(Dispatchers.IO) {
        try {
            val exportDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
            // Keep cache tidy
            exportDir.listFiles()?.forEach { it.delete() }

            val safeName = document.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "ImageCraft" }
            val outFile = File(exportDir, "$safeName.${format.ext}")
            val bg = if (format == ExportFormat.JPEG) Color.WHITE else Color.TRANSPARENT
            val bmp = CanvasCompositor.flattenDocument(document, scale.factor, bg)

            FileOutputStream(outFile).use { stream ->
                val compressFormat = when (format) {
                    ExportFormat.PNG -> Bitmap.CompressFormat.PNG
                    ExportFormat.JPEG -> Bitmap.CompressFormat.JPEG
                    ExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                }
                bmp.compress(compressFormat, quality.coerceIn(10, 100), stream)
            }
            bmp.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Result.success(Intent.createChooser(intent, "Share ${document.title}"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

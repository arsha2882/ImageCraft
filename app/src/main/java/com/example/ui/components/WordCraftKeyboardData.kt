package com.example.ui.components

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

enum class WcLang(
    val code: String,
    val label: String,
    val speechLocale: String
) {
    EN("en", "EN", "en-IN"),
    TA("ta", "தமிழ்", "ta-IN"),
    HI("hi", "हिन्दी", "hi-IN"),
    TE("te", "తెలుగు", "te-IN")
}

enum class WcLayer { ABC, SYM, EMOJI }

object WordCraftKeyboardData {

    val abc: List<List<String>> = listOf(
        listOf("Q", "W", "E", "R", "T", "Y", "U", "I", "O", "P"),
        listOf("A", "S", "D", "F", "G", "H", "J", "K", "L"),
        listOf("SHIFT", "Z", "X", "C", "V", "B", "N", "M", "BKSP"),
        listOf("123", "EMOJI", "SPACE", "ENTER")
    )

    val ta: List<List<String>> = listOf(
        listOf("அ", "ஆ", "இ", "ஈ", "உ", "ஊ", "எ", "ஏ", "ஐ", "ஒ"),
        listOf("க", "ங", "ச", "ஞ", "ட", "ண", "த", "ந", "ப", "ம"),
        listOf("SHIFT", "ய", "ர", "ல", "வ", "ழ", "ள", "ற", "BKSP"),
        listOf("123", "EMOJI", "SPACE", "ENTER")
    )

    val taShift: List<List<String>> = listOf(
        listOf("ஓ", "ஔ", "ஃ", "ா", "ி", "ீ", "ு", "ூ", "ெ", "ே"),
        listOf("ை", "ொ", "ோ", "ௌ", "்", "ஜ", "ஷ", "ஸ", "ஹ", "க்ஷ"),
        listOf("SHIFT", "ய", "ர", "ல", "வ", "ண", "ன", "ற", "BKSP"),
        listOf("123", "EMOJI", "SPACE", "ENTER")
    )

    val hi: List<List<String>> = listOf(
        listOf("अ", "आ", "इ", "ई", "उ", "ऊ", "ए", "ऐ", "ओ", "औ"),
        listOf("क", "ख", "ग", "घ", "च", "छ", "ज", "झ", "ट", "ठ"),
        listOf("SHIFT", "ड", "ढ", "ण", "त", "थ", "द", "ध", "BKSP"),
        listOf("123", "EMOJI", "SPACE", "ENTER")
    )

    val hiShift: List<List<String>> = listOf(
        listOf("ा", "ि", "ी", "ु", "ू", "े", "ै", "ो", "ौ", "्"),
        listOf("न", "प", "फ", "ब", "भ", "म", "य", "र", "ल", "व"),
        listOf("SHIFT", "श", "ष", "स", "ह", "ं", "ँ", "ः", "BKSP"),
        listOf("123", "EMOJI", "SPACE", "ENTER")
    )

    val te: List<List<String>> = listOf(
        listOf("అ", "ఆ", "ఇ", "ఈ", "ఉ", "ఊ", "ఎ", "ఏ", "ఐ", "ఒ"),
        listOf("క", "ఖ", "గ", "ఘ", "చ", "ఛ", "జ", "ఝ", "ట", "ఠ"),
        listOf("SHIFT", "డ", "ఢ", "ణ", "త", "థ", "ద", "ధ", "BKSP"),
        listOf("123", "EMOJI", "SPACE", "ENTER")
    )

    val teShift: List<List<String>> = listOf(
        listOf("ఓ", "ఔ", "ా", "ి", "ీ", "ు", "ూ", "ె", "ే", "ై"),
        listOf("ొ", "ో", "ౌ", "్", "న", "ప", "ఫ", "బ", "భ", "మ"),
        listOf("SHIFT", "య", "ర", "ల", "వ", "శ", "ష", "స", "BKSP"),
        listOf("123", "EMOJI", "SPACE", "ENTER")
    )

    val sym: List<List<String>> = listOf(
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0"),
        listOf("@", "#", "₹", "%", "&", "-", "+", "(", ")", "/"),
        listOf("SHIFT", "*", "\"", "'", ":", ";", "!", "?", "BKSP"),
        listOf("ABC", "EMOJI", "SPACE", "ENTER")
    )

    val emoji: List<List<String>> = listOf(
        listOf("😊", "😂", "❤️", "👍", "🙏", "🎉", "🔥", "⭐", "✅", "✨"),
        listOf("📄", "✍️", "📌", "💡", "📊", "📅", "📧", "🔔", "🎯", "🚀"),
        listOf("😎", "🤝", "🙌", "💪", "👏", "😍", "🤔", "👌", "BKSP"),
        listOf("ABC", "123", "SPACE", "ENTER")
    )

    val starters: Map<WcLang, List<String>> = mapOf(
        WcLang.EN to listOf("Hello", "Thank", "Please", "I"),
        WcLang.TA to listOf("வணக்கம்", "நன்றி", "நான்", "எப்படி"),
        WcLang.HI to listOf("नमस्ते", "धन्यवाद", "मैं", "आप"),
        WcLang.TE to listOf("నమస్కారం", "ధన్యవాదాలు", "నేను", "మీరు")
    )

    val dictionary: Map<WcLang, List<String>> = mapOf(
        WcLang.EN to listOf(
            "Hello", "Thank", "Please", "Good", "Morning", "Evening", "Night", "Sorry", "Welcome", "Dear", "Regards", "Sincerely",
            "the", "and", "for", "with", "that", "this", "have", "from", "will", "your", "about", "would", "there", "their", "what",
            "when", "where", "which", "could", "should", "think", "because", "between", "through", "after", "before", "always",
            "meeting", "project", "report", "document", "update", "tomorrow", "today", "yesterday", "friend", "family",
            "work", "office", "company", "manager", "team", "message", "email", "letter", "address", "number", "phone", "date",
            "time", "year", "month", "week", "schedule", "confirm", "approve", "review", "submit", "attached", "complete", "done",
            "need", "help", "want", "know", "like", "make", "take", "come", "going", "doing", "looking", "working", "calling",
            "sending", "sharing", "writing", "reading", "learning", "using", "starting", "checking", "asking", "thanks",
            "happy", "great", "nice", "best", "well", "very", "really", "actually", "already", "maybe", "never", "often", "soon",
            "right", "left", "next", "last", "first", "second", "every", "other", "someone", "everyone", "something", "anything",
            "everything", "nothing", "understand", "question", "answer", "important", "details", "information", "summary", "notes"
        ),
        WcLang.TA to listOf(
            "வணக்கம்", "நன்றி", "நான்", "நீங்கள்", "நீ", "எப்படி", "இருக்கீங்க", "நல்லா", "இருக்கேன்", "என்ன", "எங்கே",
            "எப்போது", "ஏன்", "எது", "வருகிறேன்", "போகிறேன்", "செய்கிறேன்", "சாப்பிட்டீங்களா", "பேசலாம்", "சரி", "ஆமாம்",
            "இல்லை", "தெரியாது", "தெரியும்", "தயவுசெய்து", "மன்னிக்கவும்", "உதவி", "வேண்டும்", "வேண்டாம்", "இன்று", "நாளை",
            "நேற்று", "காலை", "மாலை", "இரவு", "வீடு", "அலுவலகம்", "வேலை", "நேரம்", "நாள்", "பெயர்", "நண்பர்", "குடும்பம்",
            "மகிழ்ச்சி", "ரொம்ப", "அன்பு", "வாழ்த்துக்கள்", "கண்டிப்பாக", "பார்க்கலாம்", "சொல்லுங்கள்", "வாருங்கள்", "போங்கள்"
        ),
        WcLang.HI to listOf(
            "नमस्ते", "धन्यवाद", "मैं", "आप", "तुम", "कैसे", "हैं", "अच्छा", "हूँ", "क्या", "कहाँ", "कब", "क्यों", "कौन",
            "जा", "आ", "रहा", "रही", "कर", "खाना", "खाया", "ठीक", "हाँ", "नहीं", "पता", "कृपया", "माफ़", "कीजिए", "मदद",
            "चाहिए", "आज", "कल", "सुबह", "शाम", "रात", "घर", "काम", "ऑफिस", "समय", "दिन", "नाम", "दोस्त", "परिवार",
            "खुशी", "बहुत", "प्यार", "बधाई", "ज़्यादा", "मिलेंगे", "बताइए", "आइए", "सुनिए", "समझ", "जरूर", "शुक्रिया"
        ),
        WcLang.TE to listOf(
            "నమస్కారం", "ధన్యవాదాలు", "నేను", "మీరు", "నువ్వు", "ఎలా", "ఉన్నారు", "బాగున్నాను", "ఏమి", "ఎక్కడ", "ఎప్పుడు",
            "ఎందుకు", "ఎవరు", "వస్తున్నాను", "వెళ్తున్నాను", "చేస్తున్నాను", "తిన్నారా", "మాట్లాడదాం", "సరే", "అవును",
            "కాదు", "తెలియదు", "తెలుసు", "దయచేసి", "క్షమించండి", "సహాయం", "కావాలి", "వద్దు", "ఈరోజు", "రేపు", "నిన్న",
            "ఉదయం", "సాయంత్రం", "రాత్రి", "ఇల్లు", "పని", "ఆఫీస్", "సమయం", "రోజు", "పేరు", "స్నేహితుడు", "కుటుంబం",
            "సంతోషం", "చాలా", "ప్రేమ", "శుభాకాంక్షలు", "ఖచ్చితంగా", "కలుద్దాం", "చెప్పండి", "రండి", "వినండి", "అర్థమైంది"
        )
    )

    fun activeRows(lang: WcLang, layer: WcLayer, shifted: Boolean): List<List<String>> {
        return when (layer) {
            WcLayer.SYM -> sym
            WcLayer.EMOJI -> emoji
            WcLayer.ABC -> when (lang) {
                WcLang.EN -> abc
                WcLang.TA -> if (shifted) taShift else ta
                WcLang.HI -> if (shifted) hiShift else hi
                WcLang.TE -> if (shifted) teShift else te
            }
        }
    }

    fun langForFontName(fontName: String): WcLang {
        val f = fontName.lowercase()
        return when {
            f.contains("tamil") || f.contains("catamaran") || f.contains("arima") || f.contains("kavivanar") -> WcLang.TA
            f.contains("devanagari") || f.contains("hind") || f.contains("rozha") || f.contains("poppins") -> WcLang.HI
            f.contains("telugu") || f.contains("mandali") || f.contains("ramabhadra") -> WcLang.TE
            else -> WcLang.EN
        }
    }

    private val wordSplitRegex = Regex("[\\s.,!?;:()\\[\\]{}\"']+")
    private val trailingWordRegex = Regex("([^\\s.,!?;:()\\[\\]{}\"']+)$")

    fun currentWordPrefix(value: TextFieldValue): String {
        val end = value.selection.start.coerceIn(0, value.text.length)
        if (end == 0) return ""
        val before = value.text.substring(0, end)
        if (before.last().isWhitespace()) return ""
        return trailingWordRegex.find(before)?.value ?: ""
    }

    fun computeSuggestions(value: TextFieldValue, lang: WcLang): List<String> {
        val prefix = currentWordPrefix(value)
        val fallback = starters[lang] ?: starters.getValue(WcLang.EN)
        if (prefix.isEmpty()) return fallback

        val pLow = prefix.lowercase()
        val docWords = value.text
            .split(wordSplitRegex)
            .filter { it.length >= 2 && !it.equals(prefix, ignoreCase = true) }
            .distinct()
        val base = dictionary[lang] ?: dictionary.getValue(WcLang.EN)
        val pool = (docWords + base).distinct()

        val starts = pool.filter { it.lowercase().startsWith(pLow) && it.lowercase() != pLow }
        val contains = pool.filter { !it.lowercase().startsWith(pLow) && it.lowercase().contains(pLow) }
        val matches = (starts + contains).take(4).let { list ->
            if (lang == WcLang.EN && prefix.first().isUpperCase()) {
                list.map { word -> word.replaceFirstChar { it.uppercaseChar() } }
            } else {
                list
            }
        }
        return matches.ifEmpty { fallback }
    }

    fun replaceCurrentWord(value: TextFieldValue, replacement: String): TextFieldValue {
        val end = value.selection.end.coerceIn(0, value.text.length)
        val start = value.selection.start.coerceIn(0, end)
        val prefix = currentWordPrefix(TextFieldValue(value.text, TextRange(start)))
        val replaceStart = (start - prefix.length).coerceAtLeast(0)
        val insert = "$replacement "
        val nextText = value.text.replaceRange(replaceStart, end, insert)
        val nextCursor = replaceStart + insert.length
        return TextFieldValue(text = nextText, selection = TextRange(nextCursor))
    }
}

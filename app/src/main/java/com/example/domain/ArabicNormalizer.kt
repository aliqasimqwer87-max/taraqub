package com.example.domain

/**
 * High-speed Arabic text normalizer & strict input validator (Gmail-only, TikTok handle, URL schemes).
 * Designed for zero-overhead live comment matching.
 */
object ArabicNormalizer {

    private val DIACRITICS_REGEX = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val PUNCT_REGEX = Regex("[\\p{Punct}\\u060C\\u061B\\u061F\\u066B\\u066C\\u06D4]+")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val TIKTOK_HANDLE_REGEX = Regex("^[a-zA-Z0-9._]{2,32}$")
    private val GMAIL_LOCAL_REGEX = Regex("^[a-zA-Z0-9.+_-]{1,64}$")

    /**
     * Normalizes Arabic variations so fast comments like "أحمد", "احمد", "الرياضٌ", "مدينه" match accurately.
     */
    fun normalize(input: String, smartArabic: Boolean = true): String {
        if (input.isBlank()) return ""
        val trimmed = input.trim().lowercase()
        if (!smartArabic) {
            return trimmed.replace(WHITESPACE_REGEX, " ")
        }
        val sb = StringBuilder(trimmed.length)
        for (ch in trimmed) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ة' -> sb.append('ه')
                'ى' -> sb.append('ي')
                'ؤ' -> sb.append('و')
                'ئ' -> sb.append('ي')
                '٠' -> sb.append('0')
                '١' -> sb.append('1')
                '٢' -> sb.append('2')
                '٣' -> sb.append('3')
                '٤' -> sb.append('4')
                '٥' -> sb.append('5')
                '٦' -> sb.append('6')
                '٧' -> sb.append('7')
                '٨' -> sb.append('8')
                '٩' -> sb.append('9')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
            .replace(DIACRITICS_REGEX, "")
            .replace(PUNCT_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    /**
     * Normalizes a Gmail address (strips dots & +alias in local part) and enforces strict @gmail.com policy.
     */
    fun validateAndNormalizeGmail(email: String): Result<String> {
        val clean = email.trim().lowercase()
        if (!clean.endsWith("@gmail.com")) {
            return Result.failure(IllegalArgumentException("يُقبل بريد Gmail (@gmail.com) حصراً لمنع الحسابات الوهمية"))
        }
        val localRaw = clean.removeSuffix("@gmail.com")
        if (!GMAIL_LOCAL_REGEX.matches(localRaw)) {
            return Result.failure(IllegalArgumentException("صيغة بريد Gmail غير صالحة"))
        }
        val canonicalLocal = localRaw.substringBefore("+").replace(".", "")
        if (canonicalLocal.isBlank()) {
            return Result.failure(IllegalArgumentException("صيغة بريد Gmail غير صالحة"))
        }
        return Result.success("$canonicalLocal@gmail.com")
    }

    /**
     * Sanitizes a TikTok Live username (removes leading @ and whitespace).
     */
    fun sanitizeTikTokUsername(raw: String): String =
        raw.trim().removePrefix("@").replace(WHITESPACE_REGEX, "")

    fun isValidTikTokUsername(raw: String): Boolean {
        val clean = sanitizeTikTokUsername(raw)
        return TIKTOK_HANDLE_REGEX.matches(clean)
    }

    /**
     * Validates external TikTok profile URL strictly allows HTTPS scheme only.
     */
    fun isValidHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.isEmpty() || (trimmed.startsWith("https://") && trimmed.length <= 200 && !trimmed.contains(" "))
    }

    /**
     * Validates WebSocket bridge URL strictly allows WSS encrypted scheme only.
     */
    fun isValidWssUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.isEmpty() || (trimmed.startsWith("wss://") && trimmed.length <= 240 && !trimmed.contains(" "))
    }
}

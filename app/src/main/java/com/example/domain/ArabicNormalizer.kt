package com.example.domain

/**
 * High-speed, zero-regex Arabic text normalizer & strict security input validator.
 * Single-pass char loop eliminates regex & intermediate String allocations during live stream bursts.
 */
object ArabicNormalizer {

    private val TIKTOK_HANDLE_REGEX = Regex("^[a-zA-Z0-9._]{2,32}$")
    private val GMAIL_LOCAL_REGEX = Regex("^[a-zA-Z0-9.+_-]{1,64}$")
    private const val MAX_NORMALIZE_LEN = 240

    /**
     * Single-pass Arabic normalizer: unifies hamza/taa marbuta/alif maqsura/digits,
     * strips diacritics/tatweel/bidi overrides, collapses punctuation & whitespace in one allocation.
     */
    fun normalize(input: String, smartArabic: Boolean = true): String {
        if (input.isEmpty()) return ""
        val limit = minOf(input.length, MAX_NORMALIZE_LEN)
        val sb = StringBuilder(limit)
        var lastWasSpace = true

        for (i in 0 until limit) {
            val raw = input[i]
            if (isInvisibleOrBidiControl(raw)) continue

            val ch = raw.lowercaseChar()
            if (smartArabic && isArabicDiacriticOrTatweel(ch)) continue

            val mapped: Char = if (smartArabic) {
                when (ch) {
                    'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                    'ة' -> 'ه'
                    'ى' -> 'ي'
                    'ؤ' -> 'و'
                    'ئ' -> 'ي'
                    '٠' -> '0'
                    '١' -> '1'
                    '٢' -> '2'
                    '٣' -> '3'
                    '٤' -> '4'
                    '٥' -> '5'
                    '٦' -> '6'
                    '٧' -> '7'
                    '٨' -> '8'
                    '٩' -> '9'
                    else -> ch
                }
            } else {
                ch
            }

            if (mapped.isWhitespace() || (smartArabic && isPunctuation(mapped))) {
                if (!lastWasSpace) {
                    sb.append(' ')
                    lastWasSpace = true
                }
            } else {
                sb.append(mapped)
                lastWasSpace = false
            }
        }

        if (sb.isNotEmpty() && sb[sb.length - 1] == ' ') {
            sb.setLength(sb.length - 1)
        }
        return sb.toString()
    }

    /**
     * Strips Unicode bidi-override/isolate and ASCII control characters from untrusted live comments
     * to prevent display spoofing or UI layout corruption during broadcasts.
     */
    fun sanitizeDisplayText(raw: String, maxLen: Int = 120): String {
        if (raw.isEmpty()) return ""
        val limit = minOf(raw.length, maxLen)
        val sb = StringBuilder(limit)
        for (i in 0 until limit) {
            val c = raw[i]
            if (!isInvisibleOrBidiControl(c) && (c >= ' ' || c == ' ')) {
                sb.append(c)
            }
        }
        return sb.toString().trim()
    }

    private fun isArabicDiacriticOrTatweel(c: Char): Boolean {
        val code = c.code
        return code in 0x0610..0x061A ||
            code in 0x064B..0x065F ||
            code == 0x0670 ||
            code == 0x0640 ||
            code in 0x06D6..0x06ED
    }

    private fun isInvisibleOrBidiControl(c: Char): Boolean {
        val code = c.code
        return code in 0x0000..0x001F ||
            code == 0x007F ||
            code in 0x200B..0x200F || // ZWSP, ZWNJ, ZWJ, LRM, RLM
            code in 0x202A..0x202E || // LRE..RLO bidi overrides
            code in 0x2066..0x2069 || // LRI..PDI bidi isolates
            code == 0xFEFF
    }

    private fun isPunctuation(c: Char): Boolean {
        val code = c.code
        if (code == 0x060C || code == 0x061B || code == 0x061F || code == 0x066B || code == 0x066C || code == 0x06D4) {
            return true
        }
        return when (Character.getType(c)) {
            Character.CONNECTOR_PUNCTUATION.toInt(),
            Character.DASH_PUNCTUATION.toInt(),
            Character.START_PUNCTUATION.toInt(),
            Character.END_PUNCTUATION.toInt(),
            Character.INITIAL_QUOTE_PUNCTUATION.toInt(),
            Character.FINAL_QUOTE_PUNCTUATION.toInt(),
            Character.OTHER_PUNCTUATION.toInt() -> true
            else -> false
        }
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

    fun sanitizeTikTokUsername(raw: String): String {
        val stripped = sanitizeDisplayText(raw, 40).removePrefix("@")
        val sb = StringBuilder(stripped.length)
        for (c in stripped) {
            if (!c.isWhitespace()) sb.append(c)
        }
        return sb.toString()
    }

    fun isValidTikTokUsername(raw: String): Boolean {
        val clean = sanitizeTikTokUsername(raw)
        return TIKTOK_HANDLE_REGEX.matches(clean)
    }

    /**
     * Validates external profile URL strictly allowing HTTPS without whitespace or embedded userinfo credentials.
     */
    fun isValidHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return true
        if (!trimmed.startsWith("https://") || trimmed.length > 240) return false
        if (trimmed.any { it.isWhitespace() || isInvisibleOrBidiControl(it) }) return false
        val authority = trimmed.removePrefix("https://").substringBefore("/")
        return authority.isNotBlank() && !authority.contains("@") && authority.contains(".")
    }

    /**
     * Validates WebSocket relay URL strictly allowing WSS encrypted scheme without embedded credentials.
     */
    fun isValidWssUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return true
        if (!trimmed.startsWith("wss://") || trimmed.length > 240) return false
        if (trimmed.any { it.isWhitespace() || isInvisibleOrBidiControl(it) }) return false
        val authority = trimmed.removePrefix("wss://").substringBefore("/")
        return authority.isNotBlank() && !authority.contains("@") && authority.contains(".")
    }
}

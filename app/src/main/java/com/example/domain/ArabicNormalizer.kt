package com.example.domain

/**
 * High-speed, zero-regex Arabic text normalizer & strict security input validator.
 * Single-pass char loop eliminates regex & intermediate String allocations during live stream bursts.
 */
object ArabicNormalizer {

    private val TIKTOK_HANDLE_REGEX = Regex("^[a-zA-Z0-9._]{2,32}$")
    private val GMAIL_LOCAL_REGEX = Regex("^[a-zA-Z0-9.+_-]{1,64}$")
    private const val MAX_NORMALIZE_LEN = 240

    const val MAX_ANSWER_CODE_POINTS = 60
    const val MAX_NORMALIZED_ANSWER_CODE_POINTS = 120
    const val MAX_WINNER_USERNAME_CODE_POINTS = 40
    const val MAX_WINNER_COMMENT_CODE_POINTS = 120

    fun codePointCount(text: String): Int =
        if (text.isEmpty()) 0 else text.codePointCount(0, text.length)

    /**
     * Truncates a string to at most [maxCodePoints] Unicode code points without splitting surrogate pairs.
     */
    fun takeCodePoints(text: String, maxCodePoints: Int): String {
        if (maxCodePoints <= 0 || text.isEmpty()) return ""
        val count = text.codePointCount(0, text.length)
        if (count <= maxCodePoints) return text
        val endOffset = text.offsetByCodePoints(0, maxCodePoints)
        return text.substring(0, endOffset)
    }

    /**
     * Verifies a text field against the exact policy enforced in firestore.rules:
     * - Unicode code-point length <= [maxCodePoints]
     * - No CR/LF or ASCII control characters
     * - Trimmed (no leading/trailing whitespace)
     * - Non-empty unless [allowEmpty] is true
     */
    fun isValidTextField(text: String, maxCodePoints: Int, allowEmpty: Boolean): Boolean {
        if (text.isEmpty()) return allowEmpty
        if (text.length != text.trim().length) return false
        var cpCount = 0
        var idx = 0
        while (idx < text.length) {
            val cp = text.codePointAt(idx)
            if (cp == '\r'.code || cp == '\n'.code || cp in 0x0000..0x001F || cp == 0x007F) {
                return false
            }
            cpCount++
            if (cpCount > maxCodePoints) return false
            idx += Character.charCount(cp)
        }
        return cpCount > 0 || allowEmpty
    }

    /**
     * Single-pass Arabic normalizer: unifies hamza/taa marbuta/alif maqsura/digits,
     * strips diacritics/tatweel/bidi overrides, collapses punctuation & whitespace,
     * and iterates by Unicode code points so surrogate pairs are never split.
     */
    fun normalize(input: String, smartArabic: Boolean = true): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(minOf(input.length, MAX_NORMALIZE_LEN))
        var lastWasSpace = true
        var cpRead = 0
        var idx = 0

        while (idx < input.length && cpRead < MAX_NORMALIZE_LEN) {
            val cp = input.codePointAt(idx)
            val charLen = Character.charCount(cp)
            idx += charLen
            cpRead++

            if (isInvisibleOrBidiControlCodePoint(cp)) {
                if (cp == '\r'.code || cp == '\n'.code || cp == '\t'.code) {
                    if (!lastWasSpace) {
                        sb.append(' ')
                        lastWasSpace = true
                    }
                }
                continue
            }

            if (charLen > 1) {
                sb.appendCodePoint(cp)
                lastWasSpace = false
                continue
            }

            val ch = cp.toChar().lowercaseChar()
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
     * Strips Unicode bidi-override/isolate, newlines (\r/\n), and ASCII control characters from text,
     * trims leading/trailing whitespace, and enforces [maxLen] in Unicode code points (never UTF-16 units)
     * so Kotlin and Firestore RE2 rules agree on emoji, surrogate pairs, and ZWJ sequences.
     */
    fun sanitizeDisplayText(raw: String, maxLen: Int = 120): String {
        if (raw.isEmpty() || maxLen <= 0) return ""
        val sb = StringBuilder(minOf(raw.length, maxLen * 2))
        var idx = 0
        while (idx < raw.length) {
            val cp = raw.codePointAt(idx)
            val charLen = Character.charCount(cp)
            idx += charLen
            if (!isInvisibleOrBidiControlCodePoint(cp) && (cp >= ' '.code || cp == ' '.code)) {
                sb.appendCodePoint(cp)
            }
        }
        val trimmed = sb.toString().trim()
        return takeCodePoints(trimmed, maxLen).trim()
    }

    private fun isArabicDiacriticOrTatweel(c: Char): Boolean {
        val code = c.code
        return code in 0x0610..0x061A ||
            code in 0x064B..0x065F ||
            code == 0x0670 ||
            code == 0x0640 ||
            code in 0x06D6..0x06ED
    }

    private fun isInvisibleOrBidiControl(c: Char): Boolean =
        isInvisibleOrBidiControlCodePoint(c.code)

    private fun isInvisibleOrBidiControlCodePoint(code: Int): Boolean =
        code in 0x0000..0x001F ||
            code == 0x007F ||
            code in 0x200B..0x200F || // ZWSP, ZWNJ, ZWJ, LRM, RLM
            code in 0x202A..0x202E || // LRE..RLO bidi overrides
            code in 0x2066..0x2069 || // LRI..PDI bidi isolates
            code == 0xFEFF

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

package com.mathamorim.hidratese.cloud

import java.security.SecureRandom

/**
 * Generates and normalizes short shareable friend codes in the format `HDS-XXXX`,
 * omitting visually ambiguous characters (`0`, `O`, `1`, `I`, `L`).
 */
object FriendCodeGenerator {

    private const val PREFIX = "HDS-"
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    private const val CODE_SUFFIX_LENGTH = 4
    private val VALID_REGEX = Regex("^HDS-[A-Z2-9]{4}$")
    private val secureRandom = SecureRandom()

    fun generate(): String {
        val sb = StringBuilder(PREFIX)
        repeat(CODE_SUFFIX_LENGTH) {
            sb.append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
        }
        return sb.toString()
    }

    /**
     * Normalizes user input such as `"hds7k9p"`, `"HDS 7k9p"`, or `"7K9P"` into `"HDS-7K9P"`.
     * Returns `null` if the normalized value does not match [VALID_REGEX].
     */
    fun normalizeOrNull(rawInput: String?): String? {
        if (rawInput.isNullOrBlank()) return null
        val cleaned = rawInput.trim().uppercase().replace(" ", "").replace("-", "")
        val candidate = when {
            cleaned.startsWith("HDS") && cleaned.length == 7 -> "HDS-${cleaned.substring(3)}"
            cleaned.length == 4 -> "HDS-$cleaned"
            else -> return null
        }
        return candidate.takeIf { VALID_REGEX.matches(it) }
    }

    fun isValid(code: String?): Boolean = code != null && VALID_REGEX.matches(code)
}

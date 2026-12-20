package com.example.ai

/**
 * Cleans and protects BRSTI's Bengali replies against accidental profanity,
 * vulgarity, gibberish, markdown clutter, or repetitive sentence loops.
 */
object SpeechSanitizer {
    private val blockedTermsRegex = Regex(
        "\\b(fuck\\w*|shit\\w*|bitch\\w*|asshole\\w*|bastard\\w*|dick\\w*|pussy\\w*|slut\\w*|whore\\w*|cunt\\w*|motherfucker\\w*|madarchod\\w*|behenchod\\w*|bhosdike\\w*|chutiya\\w*|haramzada\\w*|kuttar baccha|khanki\\w*|magi\\w*|banchod\\w*|choda\\w*|randi\\w*)\\b",
        RegexOption.IGNORE_CASE
    )

    private val bengaliBlockedWords = listOf(
        "মাগি", "খানকি", "চোদা", "চুদি", "বাঞ্চোত", "মাদারচোদ",
        "হারামজাদা", "শুয়োরের বাচ্চা", "কুত্তার বাচ্চা", "বেশ্যা", "রান্ডি"
    )

    fun sanitizeReply(raw: String, ownerName: String = "বস"): String {
        val owner = ownerName.trim().ifBlank { "বস" }
        var cleaned = raw
            .replace("[SILENCE]", "", ignoreCase = true)
            .replace(Regex("[*_`~#]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        if (cleaned.isEmpty()) return ""

        // Replace any accidental unsafe or vulgar terms cleanly
        cleaned = blockedTermsRegex.replace(cleaned, "দুষ্টু")
        bengaliBlockedWords.forEach { bad ->
            if (cleaned.contains(bad)) {
                cleaned = cleaned.replace(bad, "আরে")
            }
        }

        // Collapse immediate duplicated consecutive sentences/clauses ("এক কথা বারবার না বলা")
        val rawSentences = cleaned.split(Regex("(?<=[।?!.])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val deduped = mutableListOf<String>()
        for (sentence in rawSentences) {
            val normalized = sentence.lowercase().replace(Regex("[।?!.\\s]+"), "")
            val prevNorm = deduped.lastOrNull()?.lowercase()?.replace(Regex("[।?!.\\s]+"), "")
            if (normalized.isNotEmpty() && normalized != prevNorm) {
                deduped.add(sentence)
            }
        }

        val finalOut = deduped.joinToString(" ").trim()
        return if (finalOut.length < 2) {
            "আচ্ছা $owner, আমি শুনছি—বলো না!"
        } else {
            finalOut
        }
    }
}

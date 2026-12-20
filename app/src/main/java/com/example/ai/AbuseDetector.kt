package com.example.ai

/**
 * Pure-Kotlin detector for severe Bengali, Banglish, and English profanity, vulgar slurs,
 * or verbal abuse directed at Naira. Used to trigger automatic device bans for abusive non-Admin users.
 */
object AbuseDetector {

    private val exactBanglaPhrases = listOf(
        "মাগি", "মাগী", "খানকি", "খানকির পোলা", "খানকির ছেলে",
        "বেশ্যা", "রান্ডি", "চুদা", "চোদা", "চুদি", "চোদি", "চুদ", "চোদ",
        "মাগির পোলা", "কুত্তার বাচ্চা", "কুকুরের বাচ্চা", "শুয়োরের বাচ্চা", "শূয়রের বাচ্চা",
        "হারামজাদা", "হারামজাদী", "হারামি", "নটির পোলা", "নটি", "বানচোত", "বাইনচোত",
        "মাদারচোদ", "ভোদাই", "ভোদা", "গুদ", "ধোন", "বাড়া", "বালের", "বালছাল",
        "শালা কুত্তা", "হিজড়া"
    )

    private val wordBoundaryRegexes = listOf(
        "fuck", "fucked", "fucker", "fucking", "motherfucker", "mf",
        "bitch", "bitches", "slut", "whore", "bastard", "asshole",
        "dick", "cock", "pussy", "cunt", "chutiya", "madarchod",
        "banchod", "behenchod", "harami", "haramjada", "khanki", "magi",
        "chuda", "choda", "chudi", "bhodai", "randi"
    ).map { word ->
        Regex("\\b${Regex.escape(word)}\\b", RegexOption.IGNORE_CASE)
    }

    fun detectAbuseReason(rawInput: String): String? {
        val text = rawInput.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase()

        for (phrase in exactBanglaPhrases) {
            if (lower.contains(phrase)) {
                return "বৃষ্টির সাথে গালি বা অশালীন ভাষা ব্যবহার করায় ডিভাইস অটো-ব্যান করা হয়েছে।"
            }
        }
        for (regex in wordBoundaryRegexes) {
            if (regex.containsMatchIn(lower)) {
                return "বৃষ্টির সাথে গালি বা অশালীন ভাষা ব্যবহার করায় ডিভাইস অটো-ব্যান করা হয়েছে।"
            }
        }
        return null
    }

    fun containsAbuse(rawInput: String): Boolean = detectAbuseReason(rawInput) != null
}

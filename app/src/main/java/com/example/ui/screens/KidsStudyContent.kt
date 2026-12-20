package com.example.ui.screens

data class KidsLetterItem(
    val symbol: String,
    val word: String,
    val emoji: String,
    val line: String,
    val speakText: String,
    val banglaMeaning: String = ""
)

data class KidsNumberItem(
    val value: Int,
    val bengaliDigit: String,
    val bengaliWord: String,
    val englishWord: String
)

data class KidsPoemOrStory(
    val id: String,
    val title: String,
    val authorOrTag: String,
    val emoji: String,
    val isEnglish: Boolean,
    val body: String,
    val moral: String = ""
)

object KidsStudyContent {

    val sworoborno: List<KidsLetterItem> = listOf(
        KidsLetterItem("অ", "অজগর", "🐍", "অ-তে অজগরটি আসছে তেড়ে", "অ, অজগর। অ-তে অজগরটি আসছে তেড়ে।"),
        KidsLetterItem("আ", "আম", "🥭", "আ-তে আমটি আমি খাব পেড়ে", "আ, আম। আ-তে আমটি আমি খাব পেড়ে।"),
        KidsLetterItem("ই", "ইঁদুর", "🐭", "ই-তে ইঁদুর ছানা ভয়ে মরে", "ই, ইঁদুর। ই-তে ইঁদুর ছানা ভয়ে মরে।"),
        KidsLetterItem("ঈ", "ঈগল", "🦅", "ঈ-তে ঈগল পাখি পাছে ধরে", "ঈ, ঈগল। ঈ-তে ঈগল পাখি পাছে ধরে।"),
        KidsLetterItem("উ", "উট", "🐫", "উ-তে উট চলেছে মুখটি তুলে", "উ, উট। উ-তে উট চলেছে মুখটি তুলে।"),
        KidsLetterItem("ঊ", "ঊষা", "🌅", "ঊ-তে ঊষার আলো ভোরের বেলায়", "ঊ, ঊষা। ঊ-তে ঊষার আলো ভোরের বেলায়।"),
        KidsLetterItem("ঋ", "ঋষি", "🧘", "ঋ-তে ঋষি মশাই বসেন পূজায়", "ঋ, ঋষি। ঋ-তে ঋষি মশাই বসেন পূজায়।"),
        KidsLetterItem("এ", "একতারা", "🪕", "এ-তে একতারাটি বাজায় বাউল", "এ, একতারা। এ-তে একতারাটি বাজায় বাউল।"),
        KidsLetterItem("ঐ", "ঐরাবত", "🐘", "ঐ-তে ঐরাবত চলেছে ধীরে", "ঐ, ঐরাবত। ঐ-তে ঐরাবত চলেছে ধীরে।"),
        KidsLetterItem("ও", "ওল", "🥔", "ও-তে ওল খেয়ো না ধরবে গলা", "ও, ওল। ও-তে ওল খেয়ো না ধরবে গলা।"),
        KidsLetterItem("ঔ", "ঔষধ", "💊", "ঔ-তে ঔষধ খেতে মিছে বলা", "ঔ, ঔষধ। ঔ-তে ঔষধ খেতে মিছে বলা।")
    )

    val byanjonborno: List<KidsLetterItem> = listOf(
        KidsLetterItem("ক", "কলম", "🖊️", "ক-তে কলম দিয়ে লিখি আমি", "ক, কলম। ক-তে কলম দিয়ে লিখি আমি।"),
        KidsLetterItem("খ", "খরগোশ", "🐰", "খ-তে খরগোশ লাফিয়ে চলে", "খ, খরগোশ। খ-তে খরগোশ লাফিয়ে চলে।"),
        KidsLetterItem("গ", "গরু", "🐄", "গ-তে গরু আমাদের দুধ দেয়", "গ, গরু। গ-তে গরু আমাদের দুধ দেয়।"),
        KidsLetterItem("ঘ", "ঘোড়া", "🐴", "ঘ-তে ঘোড়া দৌড়ায় জোরে", "ঘ, ঘোড়া। ঘ-তে ঘোড়া দৌড়ায় জোরে।"),
        KidsLetterItem("ঙ", "ব্যাঙ", "🐸", "ঙ-তে ব্যাঙ ডাকে বর্ষাকালে", "ঙ, ব্যাঙ। ঙ-তে ব্যাঙ ডাকে বর্ষাকালে।"),
        KidsLetterItem("চ", "চশমা", "👓", "চ-তে চশমা চোখে দাদু পড়েন", "চ, চশমা। চ-তে চশমা চোখে দাদু পড়েন।"),
        KidsLetterItem("ছ", "ছাতা", "☂️", "ছ-তে ছাতা মাথায় বৃষ্টিতে যাই", "ছ, ছাতা। ছ-তে ছাতা মাথায় বৃষ্টিতে যাই।"),
        KidsLetterItem("জ", "জাহাজ", "🚢", "জ-তে জাহাজ ভাসে সাগর জলে", "জ, জাহাজ। জ-তে জাহাজ ভাসে সাগর জলে।"),
        KidsLetterItem("ঝ", "ঝুড়ি", "🧺", "ঝ-তে ঝুড়ি ভরা মিষ্টি ফল", "ঝ, ঝুড়ি। ঝ-তে ঝুড়ি ভরা মিষ্টি ফল।"),
        KidsLetterItem("ঞ", "মিয়া", "😸", "ঞ-তে মিঞা বিড়াল ডাকে", "ঞ, মিঞা বিড়াল ডাকে।"),
        KidsLetterItem("ট", "টিয়া", "🦜", "ট-তে টিয়া পাখির ঠোঁটটি লাল", "ট, টিয়া। ট-তে টিয়া পাখির ঠোঁটটি লাল।"),
        KidsLetterItem("ঠ", "ঠেলাগাড়ি", "🛒", "ঠ-তে ঠেলাগাড়ি চলে পথে", "ঠ, ঠেলাগাড়ি। ঠ-তে ঠেলাগাড়ি চলে পথে।"),
        KidsLetterItem("ড", "ডিম", "🥚", "ড-তে ডিম খেলে শক্তি বাড়ে", "ড, ডিম। ড-তে ডিম খেলে শক্তি বাড়ে।"),
        KidsLetterItem("ঢ", "ঢোল", "🥁", "ঢ-তে ঢোল বাজে তালে তালে", "ঢ, ঢোল। ঢ-তে ঢোল বাজে তালে তালে।"),
        KidsLetterItem("ণ", "হরিণ", "🦌", "ণ-তে হরিণ ছোটে বনের মাঝে", "ণ, হরিণ। ণ-তে হরিণ ছোটে বনের মাঝে।"),
        KidsLetterItem("ত", "তরমুজ", "🍉", "ত-তে তরমুজ খেতে ভারি মিষ্টি", "ত, তরমুজ। ত-তে তরমুজ খেতে ভারি মিষ্টি।"),
        KidsLetterItem("থ", "থালা", "🍽️", "থ-তে থালায় ভাত বেড়ে দাও", "থ, থালা। থ-তে থালায় ভাত বেড়ে দাও।"),
        KidsLetterItem("দ", "দোয়েল", "🐦", "দ-তে দোয়েল আমাদের জাতীয় পাখি", "দ, দোয়েল। দ-তে দোয়েল আমাদের জাতীয় পাখি।"),
        KidsLetterItem("ধ", "ধান", "🌾", "ধ-তে ধান ফলে সোনার মাঠে", "ধ, ধান। ধ-তে ধান ফলে সোনার মাঠে।"),
        KidsLetterItem("ন", "নৌকা", "⛵", "ন-তে নৌকা চলে নদীর বুকে", "ন, নৌকা। ন-তে নৌকা চলে নদীর বুকে।"),
        KidsLetterItem("প", "পাখি", "🕊️", "প-তে পাখি উড়ে নীল আকাশে", "প, পাখি। প-তে পাখি উড়ে নীল আকাশে।"),
        KidsLetterItem("ফ", "ফুল", "🌸", "ফ-তে ফুল ফোটে বাগানে", "ফ, ফুল। ফ-তে ফুল ফোটে বাগানে।"),
        KidsLetterItem("ব", "বই", "📚", "ব-তে বই পড়ে হই জ্ঞানী", "ব, বই। ব-তে বই পড়ে হই জ্ঞানী।"),
        KidsLetterItem("ভ", "ভাল্লুক", "🐻", "ভ-তে ভাল্লুক থাকে গভীর বনে", "ভ, ভাল্লুক। ভ-তে ভাল্লুক থাকে গভীর বনে।"),
        KidsLetterItem("ম", "মাছ", "🐟", "ম-তে মাছ সাঁতার কাটে জলে", "ম, মাছ। ম-তে মাছ সাঁতার কাটে জলে।"),
        KidsLetterItem("য", "যাঁতা", "⚙️", "য-তে যাঁতা ঘোরে ধীরে ধীরে", "য, যাঁতা। য-তে যাঁতা ঘোরে ধীরে ধীরে।"),
        KidsLetterItem("র", "রংধনু", "🌈", "র-তে রংধনু ওঠে বৃষ্টির পর", "র, রংধনু। র-তে রংধনু ওঠে বৃষ্টির পর।"),
        KidsLetterItem("ল", "লাটিম", "🪀", "ল-তে লাটিম ঘোরে বনবনিয়ে", "ল, লাটিম। ল-তে লাটিম ঘোরে বনবনিয়ে।"),
        KidsLetterItem("শ", "শাপলা", "🪷", "শ-তে শাপলা আমাদের জাতীয় ফুল", "শ, শাপলা। শ-তে শাপলা আমাদের জাতীয় ফুল।"),
        KidsLetterItem("ষ", "ষাঁড়", "🐂", "ষ-তে ষাঁড় চলে মাঠ জুড়ে", "ষ, ষাঁড়। ষ-তে ষাঁড় চলে মাঠ জুড়ে।"),
        KidsLetterItem("স", "সিংহ", "🦁", "স-তে সিংহ বনের রাজা", "স, সিংহ। স-তে সিংহ বনের রাজা।"),
        KidsLetterItem("হ", "হাঁস", "🦆", "হ-তে হাঁস ভাসে পুকুর জলে", "হ, হাঁস। হ-তে হাঁস ভাসে পুকুর জলে।"),
        KidsLetterItem("ড়", "ঘড়ি", "⌚", "ড়-তে ঘড়ি বলে সঠিক সময়", "ড়, ঘড়ি। ড়-তে ঘড়ি বলে সঠিক সময়।"),
        KidsLetterItem("ঢ়", "আষাঢ়", "🌧️", "ঢ়-তে আষাঢ় মাসে নামে বৃষ্টি", "ঢ়, আষাঢ়। ঢ়-তে আষাঢ় মাসে নামে বৃষ্টি।"),
        KidsLetterItem("য়", "ময়ূর", "🦚", "য়-তে ময়ূর নাচে পেখম তুলে", "য়, ময়ূর। য়-তে ময়ূর নাচে পেখম তুলে।"),
        KidsLetterItem("ৎ", "উৎসব", "🎉", "ৎ-তে উৎসব আনে সবার খুশি", "খণ্ড-ত, উৎসব। উৎসব আনে সবার খুশি।"),
        KidsLetterItem("ং", "চিংড়ি", "🦐", "ং-তে চিংড়ি থাকে নদীর জলে", "অনুস্বার, চিংড়ি।"),
        KidsLetterItem("ঃ", "দুঃখ", "🌧️", "ঃ-তে দুঃখ ভুলে হাসি মুখে থাকি", "বিসর্গ। দুঃখ ভুলে হাসি মুখে থাকি।"),
        KidsLetterItem("ঁ", "চাঁদ", "🌙", "ঁ-তে চাঁদ ওঠে রাতের আকাশে", "চন্দ্রবিন্দু, চাঁদ। চাঁদ ওঠে রাতের আকাশে।")
    )

    val englishAlphabet: List<KidsLetterItem> = listOf(
        KidsLetterItem("A", "Apple", "🍎", "A for Apple", "A for Apple", "আপেল"),
        KidsLetterItem("B", "Ball", "⚽", "B for Ball", "B for Ball", "বল"),
        KidsLetterItem("C", "Cat", "🐱", "C for Cat", "C for Cat", "বিড়াল"),
        KidsLetterItem("D", "Dog", "🐶", "D for Dog", "D for Dog", "কুকুর"),
        KidsLetterItem("E", "Elephant", "🐘", "E for Elephant", "E for Elephant", "হাতি"),
        KidsLetterItem("F", "Fish", "🐟", "F for Fish", "F for Fish", "মাছ"),
        KidsLetterItem("G", "Grapes", "🍇", "G for Grapes", "G for Grapes", "আঙ্গুর"),
        KidsLetterItem("H", "Hat", "🎩", "H for Hat", "H for Hat", "টুপি"),
        KidsLetterItem("I", "Ice Cream", "🍦", "I for Ice Cream", "I for Ice Cream", "আইসক্রিম"),
        KidsLetterItem("J", "Jug", "🫗", "J for Jug", "J for Jug", "জগ"),
        KidsLetterItem("K", "Kite", "🪁", "K for Kite", "K for Kite", "ঘুড়ি"),
        KidsLetterItem("L", "Lion", "🦁", "L for Lion", "L for Lion", "সিংহ"),
        KidsLetterItem("M", "Mango", "🥭", "M for Mango", "M for Mango", "আম"),
        KidsLetterItem("N", "Nest", "🪹", "N for Nest", "N for Nest", "পাখির বাসা"),
        KidsLetterItem("O", "Orange", "🍊", "O for Orange", "O for Orange", "কমলা"),
        KidsLetterItem("P", "Parrot", "🦜", "P for Parrot", "P for Parrot", "টিয়া পাখি"),
        KidsLetterItem("Q", "Queen", "👑", "Q for Queen", "Q for Queen", "রানী"),
        KidsLetterItem("R", "Rose", "🌹", "R for Rose", "R for Rose", "গোলাপ"),
        KidsLetterItem("S", "Sun", "☀️", "S for Sun", "S for Sun", "সূর্য"),
        KidsLetterItem("T", "Tiger", "🐯", "T for Tiger", "T for Tiger", "বাঘ"),
        KidsLetterItem("U", "Umbrella", "☂️", "U for Umbrella", "U for Umbrella", "ছাতা"),
        KidsLetterItem("V", "Van", "🚐", "V for Van", "V for Van", "ভ্যানগাড়ি"),
        KidsLetterItem("W", "Watch", "⌚", "W for Watch", "W for Watch", "ঘড়ি"),
        KidsLetterItem("X", "Xylophone", "🎼", "X for Xylophone", "X for Xylophone", "বাদ্যযন্ত্র"),
        KidsLetterItem("Y", "Yak", "🐃", "Y for Yak", "Y for Yak", "চমরী গাই"),
        KidsLetterItem("Z", "Zebra", "🦓", "Z for Zebra", "Z for Zebra", "জেব্রা")
    )

    private val bengaliDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')

    fun toBengaliDigits(number: Int): String = number.toString().map { ch ->
        if (ch in '0'..'9') bengaliDigits[ch - '0'] else ch
    }.joinToString("")

    private val bengaliNumberWords = arrayOf(
        "", "এক", "দুই", "তিন", "চার", "পাঁচ", "ছয়", "সাত", "আট", "নয়", "দশ",
        "এগারো", "বারো", "তেরো", "চৌদ্দ", "পনেরো", "ষোলো", "সতেরো", "আঠারো", "উনিশ", "বিশ",
        "একুশ", "বাইশ", "তেইশ", "চব্বিশ", "পঁচিশ", "ছাব্বিশ", "সাতাশ", "আটাশ", "ঊনত্রিশ", "ত্রিশ",
        "একত্রিশ", "বত্রিশ", "তেত্রিশ", "চৌত্রিশ", "পঁয়ত্রিশ", "ছত্রিশ", "সাঁইত্রিশ", "আটত্রিশ", "ঊনচল্লিশ", "চল্লিশ",
        "একচল্লিশ", "বিয়াল্লিশ", "তেতাল্লিশ", "চুয়াল্লিশ", "পঁয়তাল্লিশ", "ছেচল্লিশ", "সাতচল্লিশ", "আটচল্লিশ", "ঊনপঞ্চাশ", "পঞ্চাশ",
        "একান্ন", "বায়ান্ন", "তিপ্পান্ন", "চুয়ান্ন", "পঞ্চান্ন", "ছাপ্পান্ন", "সাতান্ন", "আটান্ন", "ঊনষাট", "ষাট",
        "একষট্টি", "বাষট্টি", "তেষট্টি", "চৌষট্টি", "পঁয়ষট্টি", "ছেষট্টি", "সাতষট্টি", "আটষট্টি", "ঊনসত্তর", "সত্তর",
        "একাত্তর", "বাহাত্তর", "তিয়াত্তর", "চুয়াত্তর", "পঁচাত্তর", "ছিয়াত্তর", "সাতাত্তর", "আটাত্তর", "ঊনআশি", "আশি",
        "একাশি", "বিরাশি", "তিরাশি", "চুরাশি", "পঁচাশি", "ছিয়াশি", "সাতাশি", "আটাশি", "ঊননব্বই", "নব্বই",
        "একানব্বই", "বিরানব্বই", "তিরানব্বই", "চুরানব্বই", "পঁচানব্বই", "ছিয়ানব্বই", "সাতানব্বই", "আটানব্বই", "নিরানব্বই", "একশো"
    )

    private val englishOnes = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
        "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"
    )
    private val englishTens = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    private fun toEnglishWord(n: Int): String = when {
        n < 20 -> englishOnes[n]
        n == 100 -> "One Hundred"
        n % 10 == 0 -> englishTens[n / 10]
        else -> "${englishTens[n / 10]} ${englishOnes[n % 10]}"
    }

    val numbers1To100: List<KidsNumberItem> = (1..100).map { n ->
        KidsNumberItem(
            value = n,
            bengaliDigit = toBengaliDigits(n),
            bengaliWord = bengaliNumberWords[n],
            englishWord = toEnglishWord(n)
        )
    }

    val bengaliPoems: List<KidsPoemOrStory> = listOf(
        KidsPoemOrStory(
            id = "bn_poem_hattimatim",
            title = "হাট্টিমা টিম টিম",
            authorOrTag = "রোকনুজ্জামান খান",
            emoji = "🐣",
            isEnglish = false,
            body = "হাট্টিমা টিম টিম,\nতারা মাঠে পাড়ে ডিম,\nতাদের খাড়া দুটো শিং,\nতারা হাট্টিমা টিম টিম।"
        ),
        KidsPoemOrStory(
            id = "bn_poem_aay_bristi",
            title = "আয় বৃষ্টি ঝেঁপে",
            authorOrTag = "লোকছড়া",
            emoji = "🌧️",
            isEnglish = false,
            body = "আয় বৃষ্টি ঝেঁপে,\nধান দেবো মেপে।\nলেবুর পাতায় করমচা,\nযা রে বৃষ্টি দূরে যা।"
        ),
        KidsPoemOrStory(
            id = "bn_poem_khokon",
            title = "খোকন খোকন ডাক পাড়ি",
            authorOrTag = "লোকছড়া",
            emoji = "🧒",
            isEnglish = false,
            body = "খোকন খোকন ডাক পাড়ি,\nখোকন গেল কার বাড়ি।\nআয় রে খোকন ঘরে আয়,\nদুধ মাখা ভাত কাকে খায়।"
        ),
        KidsPoemOrStory(
            id = "bn_poem_chotoder_bhor",
            title = "আমি হবো সকাল বেলার পাখি",
            authorOrTag = "কাজী নজরুল ইসলাম",
            emoji = "🐦",
            isEnglish = false,
            body = "আমি হবো সকাল বেলার পাখি,\nসবার আগে কুসুম বাগে উঠবো আমি ডাকি।\nসুয্যি মামা জাগার আগে উঠবো আমি জেগে,\nহয়নি সকাল ঘুমো এখন, মা বলবেন রেগে!"
        ),
        KidsPoemOrStory(
            id = "bn_poem_noton",
            title = "নোটন নোটন পায়রাগুলি",
            authorOrTag = "লোকছড়া",
            emoji = "🕊️",
            isEnglish = false,
            body = "নোটন নোটন পায়রাগুলি ঝোটন বেঁধেছে,\nওপারেতে ছেলেমেয়ে নাইতে নেমেছে।\nদুই ধারে দুই রুই কাতলা ভেসে উঠেছে,\nকে দেখেছে কে দেখেছে দাদা দেখেছে।"
        ),
        KidsPoemOrStory(
            id = "bn_poem_chand",
            title = "আয় আয় চাঁদ মামা",
            authorOrTag = "লোকছড়া",
            emoji = "🌙",
            isEnglish = false,
            body = "আয় আয় চাঁদ মামা টিপ দিয়ে যা,\nচাঁদের কপালে চাঁদ টিপ দিয়ে যা।\nধান ভানলে কুঁড়ো দেবো, মাছ কাটলে মুড়ো দেবো,\nকালো গাইয়ের দুধ দেবো, দুধ খাবার বাটি দেবো।"
        )
    )

    val englishPoems: List<KidsPoemOrStory> = listOf(
        KidsPoemOrStory(
            id = "en_poem_twinkle",
            title = "Twinkle Twinkle Little Star",
            authorOrTag = "Classic Rhyme",
            emoji = "⭐",
            isEnglish = true,
            body = "Twinkle, twinkle, little star,\nHow I wonder what you are!\nUp above the world so high,\nLike a diamond in the sky."
        ),
        KidsPoemOrStory(
            id = "en_poem_baa",
            title = "Baa, Baa, Black Sheep",
            authorOrTag = "Classic Rhyme",
            emoji = "🐑",
            isEnglish = true,
            body = "Baa, baa, black sheep,\nHave you any wool?\nYes sir, yes sir, three bags full!\nOne for the master, and one for the dame,\nAnd one for the little boy who lives down the lane."
        ),
        KidsPoemOrStory(
            id = "en_poem_humpty",
            title = "Humpty Dumpty",
            authorOrTag = "Classic Rhyme",
            emoji = "🥚",
            isEnglish = true,
            body = "Humpty Dumpty sat on a wall,\nHumpty Dumpty had a great fall.\nAll the king's horses and all the king's men,\nCouldn't put Humpty together again."
        ),
        KidsPoemOrStory(
            id = "en_poem_rain",
            title = "Rain, Rain, Go Away",
            authorOrTag = "Classic Rhyme",
            emoji = "☔",
            isEnglish = true,
            body = "Rain, rain, go away,\nCome again another day.\nLittle children want to play,\nRain, rain, go away!"
        ),
        KidsPoemOrStory(
            id = "en_poem_johny",
            title = "Johnny Johnny Yes Papa",
            authorOrTag = "Classic Rhyme",
            emoji = "🍬",
            isEnglish = true,
            body = "Johnny, Johnny? Yes, Papa!\nEating sugar? No, Papa!\nTelling lies? No, Papa!\nOpen your mouth! Ha, ha, ha!"
        )
    )

    val stories: List<KidsPoemOrStory> = listOf(
        KidsPoemOrStory(
            id = "bn_story_crow",
            title = "তৃষ্ণার্ত কাকের বুদ্ধি",
            authorOrTag = "বাংলা শিক্ষণীয় গল্প",
            emoji = "🐦‍⬛",
            isEnglish = false,
            body = "গরমের দিনে একটি কাক খুব তৃষ্ণার্ত হয়ে পড়ল। অনেক খোঁজার পর সে একটি কলসি দেখতে পেল, কিন্তু তাতে পানি ছিল একদম নিচে। কাকটি বুদ্ধি করে ছোট ছোট নুড়ি পাথর এনে কলসির ভেতরে ফেলতে লাগল। ধীরে ধীরে পানি ওপরে উঠে এল। তখন কাকটি পেট ভরে পানি খেয়ে খুশি মনে উড়ে গেল।",
            moral = "বুদ্ধি আর পরিশ্রম থাকলে কঠিন কাজও সহজ হয়।"
        ),
        KidsPoemOrStory(
            id = "bn_story_hare_tortoise",
            title = "খরগোশ ও কচ্ছপ",
            authorOrTag = "বাংলা শিক্ষণীয় গল্প",
            emoji = "🐢",
            isEnglish = false,
            body = "এক বনে ছিল এক দ্রুতগামী খরগোশ আর এক ধীরগতির কচ্ছপ। খরগোশ কচ্ছপকে নিয়ে হাসাহাসি করলে তাদের মধ্যে দৌড় প্রতিযোগিতা শুরু হয়। খরগোশ অনেক এগিয়ে গিয়ে অহংকার করে গাছের নিচে ঘুমিয়ে পড়ল। কিন্তু কচ্ছপ না থেমে ধীরে ধীরে হেঁটে সবার আগে গন্তব্যে পৌঁছে জিতে গেল।",
            moral = "ধৈর্য ও নিয়মিত চেষ্টাতেই সাফল্য আসে।"
        ),
        KidsPoemOrStory(
            id = "bn_story_honest_boy",
            title = "সত্যবাদী রাখাল বালক",
            authorOrTag = "বাংলা শিক্ষণীয় গল্প",
            emoji = "🌾",
            isEnglish = false,
            body = "এক গ্রামে ছিল এক রাখাল ছেলে। সে দুষ্টুমি করে চিৎকার করে বলত বাঘ এসেছে! গ্রামবাসী ছুটে এলে সে হাসত। একদিন সত্যিই বাঘ এল, কিন্তু বারবার মিথ্যা বলার কারণে কেউ আর তাকে বিশ্বাস করল না। সেদিন সে বুঝতে পারল মিথ্যা বলা কত খারাপ।",
            moral = "সর্বদা সত্য কথা বলা উচিত, মিথ্যাবাদীকে কেউ বিশ্বাস করে না।"
        ),
        KidsPoemOrStory(
            id = "en_story_lion_mouse",
            title = "The Lion and the Mouse",
            authorOrTag = "English Moral Story",
            emoji = "🦁",
            isEnglish = true,
            body = "One day a sleeping lion caught a tiny mouse. The mouse begged for mercy and promised to help him someday. The lion laughed and let him go. Later, the lion was trapped in a hunter's net. The little mouse ran over, chewed the ropes, and set the lion free.",
            moral = "Kindness is never wasted, no matter how small you are."
        ),
        KidsPoemOrStory(
            id = "en_story_ant_dove",
            title = "The Ant and the Dove",
            authorOrTag = "English Moral Story",
            emoji = "🕊️",
            isEnglish = true,
            body = "An ant fell into a river and a kind dove dropped a leaf to save him. Days later, a hunter aimed at the dove. The grateful ant quickly bit the hunter's foot so the dove could fly away safely.",
            moral = "One good turn deserves another."
        ),
        KidsPoemOrStory(
            id = "en_story_golden_egg",
            title = "The Goose with Golden Eggs",
            authorOrTag = "English Moral Story",
            emoji = "🪿",
            isEnglish = true,
            body = "A farmer owned a magical goose that laid one golden egg every day. He grew greedy and wanted all the eggs at once, so he lost the goose and found nothing inside. He realized how foolish greed can be.",
            moral = "Be thankful for what you have and never be greedy."
        )
    )
}

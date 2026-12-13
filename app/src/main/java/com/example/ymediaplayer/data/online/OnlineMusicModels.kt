package com.example.ymediaplayer.data.online

enum class OnlineMusicSource(val id: String, val label: String, val badge: String) {
    JIOSAAVN("SAAVN", "JioSaavn", "320kbps AAC"),
    YOUTUBE_MUSIC("YTM", "YouTube Music", "Official · Opus/AAC")
}

enum class OnlineChartWindow(val id: String, val label: String, val subtitleLabel: String) {
    DAY("DAY", "Today", "Today's"),
    WEEK("WEEK", "Week", "This Week's"),
    MONTH("MONTH", "Month", "This Month's")
}

enum class OnlineCountry(
    val code: String,
    val label: String,
    val flag: String
) {
    INDIA("IN", "India", "🇮🇳"),
    GLOBAL("ZZ", "Global", "🌐"),
    IRAN("IR", "Iran", "🇮🇷"),
    INDONESIA("ID", "Indonesia", "🇮🇩"),
    USA("US", "USA", "🇺🇸"),
    UK("GB", "UK", "🇬🇧"),
    CANADA("CA", "Canada", "🇨🇦"),
    AUSTRALIA("AU", "Australia", "🇦🇺"),
    UAE("AE", "UAE", "🇦🇪"),
    SOUTH_KOREA("KR", "South Korea", "🇰🇷"),
    JAPAN("JP", "Japan", "🇯🇵"),
    GERMANY("DE", "Germany", "🇩🇪"),
    FRANCE("FR", "France", "🇫🇷"),
    BRAZIL("BR", "Brazil", "🇧🇷")
}

enum class OnlineLanguage(
    val id: String,
    val label: String,
    val shortLabel: String,
    val queryHint: String,
    val saavnLang: String? = null
) {
    ALL("ALL", "All Languages", "All", "", null),
    HINDI("HINDI", "Hindi / हिंदी", "Hindi", "Hindi", "hindi"),
    ENGLISH("ENGLISH", "English", "English", "English", "english"),
    PUNJABI("PUNJABI", "Punjabi / ਪੰਜਾਬੀ", "Punjabi", "Punjabi", "punjabi"),
    TAMIL("TAMIL", "Tamil / தமிழ்", "Tamil", "Tamil", "tamil"),
    TELUGU("TELUGU", "Telugu / తెలుగు", "Telugu", "Telugu", "telugu"),
    MALAYALAM("MALAYALAM", "Malayalam / മലയാളം", "Malayalam", "Malayalam", "malayalam"),
    BENGALI("BENGALI", "Bengali / বাংলা", "Bengali", "Bengali", "bengali"),
    MARATHI("MARATHI", "Marathi / मराठी", "Marathi", "Marathi", "marathi"),
    BHOJPURI("BHOJPURI", "Bhojpuri", "Bhojpuri", "Bhojpuri", "bhojpuri"),
    HARYANVI("HARYANVI", "Haryanvi", "Haryanvi", "Haryanvi", "haryanvi")
}

enum class OnlineVibeFilter(
    val id: String,
    val label: String,
    val supportsWindow: Boolean
) {
    TRENDING("TRENDING", "Trending", supportsWindow = true),
    NEW_RELEASES("NEW_RELEASES", "New Releases", supportsWindow = false),
    VIRAL("VIRAL", "Viral Hits", supportsWindow = false),
    ROMANTIC("ROMANTIC", "Romantic", supportsWindow = false),
    SAD("SAD", "Sad / Soul", supportsWindow = false),
    PARTY("PARTY", "Party / Gym", supportsWindow = false),
    LOFI("LOFI", "Lo-Fi / Chill", supportsWindow = false),
    EVERGREEN_90S("EVERGREEN_90S", "90s Hits", supportsWindow = false),
    DEVOTIONAL("DEVOTIONAL", "Devotional", supportsWindow = false)
}

enum class OnlineSearchTab(val id: String, val label: String) {
    SONGS("SONGS", "Songs"),
    ALBUMS("ALBUMS", "Albums"),
    PLAYLISTS("PLAYLISTS", "Playlists"),
    ARTISTS("ARTISTS", "Artists")
}

data class OnlineCollection(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val source: OnlineMusicSource,
    val type: OnlineSearchTab
)

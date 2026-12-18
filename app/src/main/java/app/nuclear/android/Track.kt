package app.nuclear.android

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val artwork: String = "",
    val streamUrl: String,
    val source: String,
    val durationMs: Long = 0L
) {
    fun label(): String = "$title — $artist"
}

package app.nuclear.android

data class AudioOption(
    val label: String,
    val url: String,
    val downloadable: Boolean = true
)

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val artwork: String = "",
    val streamUrl: String,
    val source: String,
    val durationMs: Long = 0L,
    val options: List<AudioOption> = listOf(AudioOption("Default", streamUrl))
) {
    fun label(): String = "$title — $artist"
}

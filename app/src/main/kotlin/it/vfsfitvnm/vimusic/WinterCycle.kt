package it.vfsfitvnm.vimusic

internal object WinterCycle {
    private val mixes=listOf("First Snow" to "winter acoustic songs","Cocoa & Jazz" to "cozy winter jazz",
        "Snowfall Study" to "winter lofi instrumental","December Romance" to "hindi winter romantic songs",
        "Holiday Road" to "christmas road trip pop songs","Christmas Eve" to "christmas eve acoustic carols",
        "Christmas Day" to "Christmas classics holiday songs","Northern Lights" to "aurora ambient electronic",
        "Fireside" to "cozy indie folk songs","Frozen City" to "winter synthwave music",
        "Winter Blues" to "winter blues guitar songs","Party Warmup" to "bollywood party dance songs",
        "Midnight Countdown" to "new year party hits","Hello 2027" to "new beginnings uplifting songs",
        "Last Snow" to "peaceful acoustic farewell songs")
    fun mix(day:Int)=mixes.getOrNull(day)
    fun period(hour:Int)=when(hour) { in 6..10 -> 0; in 11..16 -> 1; in 17..19 -> 2; else -> 3 }
    fun thaw(day:Int,seconds:Int,fraction:Float)=when(day) {
        12 -> ((seconds-86390+fraction)/10f).coerceIn(0f,1f)
        13,14 -> 1f
        else -> 0f
    }
}

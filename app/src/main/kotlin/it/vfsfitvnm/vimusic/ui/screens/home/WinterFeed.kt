package it.vfsfitvnm.vimusic.ui.screens.home

internal data class WinterMood(val title:String, val query:String, val color:Long)
internal object WinterFeed {
    private val snow = WinterMood("Snowfall Lo-fi","snowy winter lofi beats",0xff527aab)
    private val cabin = WinterMood("Cozy Acoustic","cozy winter acoustic songs",0xffad6449)
    private val holiday = WinterMood("Christmas Hits","Christmas classics holiday songs",0xffb6354a)
    private val jazz = WinterMood("Christmas Jazz","Christmas jazz songs",0xff237667)
    private val hindi = WinterMood("Winter Romance","Hindi winter romantic songs",0xff975579)
    private val night = WinterMood("Northern Lights","winter ambient electronic songs",0xff476aa1)
    private val party = WinterMood("New Year Party","New Year dance party hits",0xff8553ad)
    private val dance = WinterMood("Bollywood Party","Bollywood new year party songs",0xffbb743a)
    private val calm = WinterMood("New Beginnings","fresh start uplifting pop songs",0xff21818e)

    fun moods(day:Int) = when(day) {
        in 0..4 -> listOf(cabin,snow,hindi,jazz)
        5,6 -> listOf(holiday,jazz,cabin,hindi)
        in 7..10 -> listOf(night,snow,hindi,cabin)
        11,12 -> listOf(party,dance,night,calm)
        13,14 -> listOf(calm,dance,party,snow)
        else -> emptyList()
    }
    // Preserve existing order. A short shelf never fills up with a block of extras.
    fun <T> mix(base:List<T>, extras:List<T>, slot:Int):List<T> {
        if(extras.isEmpty()) return base
        if(base.isEmpty()) return extras.take(1)
        val result=base.toMutableList()
        for((i,item) in extras.withIndex()) {
            val index=slot+i*4
            if(index>result.size && i>0) break
            result.add(index.coerceAtMost(result.size),item)
        }
        return result
    }
}

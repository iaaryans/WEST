package it.vfsfitvnm.vimusic

import java.time.*

internal object Journey {
    val first=LocalDate.of(2026,12,19)
    val limits=listOf(15,30,60,120,300,600)
    val rewards=listOf("Headphones","Lantern","Fairy lights","Aurora","Golden Frosty","Gold souvenir")
    fun level(ms:Long)=limits.count{ms>=it*60000L}
    fun unlock(date:LocalDate):LocalDate {
        val christmas=LocalDate.of(date.year,12,25)
        return if(date<christmas) christmas else christmas.plusYears(1)
    }
    fun weather(title:String):Int {
        val t=title.lowercase()
        return when {
            listOf("party","dance","club","disco","edm").any { it in t } -> 1
            listOf("sad","broken","heartbreak","dard","alone").any { it in t } -> 2
            listOf("lofi","lo-fi","lo fi","sleep","chill").any { it in t } -> 3
            listOf("love","romantic","ishq","pyaar","mohabbat").any { it in t } -> 4
            listOf("rock","workout","power","energy","remix").any { it in t } -> 5
            else -> 0
        }
    }
    fun nightMs(end:Long,duration:Long,zone:ZoneId):Long {
        val date=Instant.ofEpochMilli(end).atZone(zone).toLocalDate()
        var value=0L
        for(i in 0L..1L) {
            val d=date.minusDays(i)
            val a=d.atStartOfDay(zone).toInstant().toEpochMilli()
            val b=d.atTime(3,0).atZone(zone).toInstant().toEpochMilli()
            value+=(minOf(end,b)-maxOf(a,end-duration)).coerceAtLeast(0)
        }
        return value
    }
}

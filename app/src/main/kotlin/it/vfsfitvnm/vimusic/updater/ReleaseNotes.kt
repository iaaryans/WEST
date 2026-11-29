package it.vfsfitvnm.vimusic.updater

/** Prefer the authored What's New section; tolerate older release descriptions. */
internal fun userFacingReleaseNotes(body: String): List<String> {
    val heading = Regex("""^#{1,6}\s+(.+)$""")
    val bullet = Regex("""^[-*•]\s+(.+)$""")
    val publicHeading = Regex("""^(what['’]s new|release highlights|highlights|new features|changelog)\s*:?\s*$""", RegexOption.IGNORE_CASE)
    val blockedHeading = Regex("""^(build(?: information| details| metadata)?|installation|in-app updates|technical details|release metadata|what['’]s changed|new contributors|full changelog|checksums|assets|license)(?:\s|:|$)""", RegexOption.IGNORE_CASE)
    val technicalLine = Regex("""^(commit(?: hash| sha)?|build(?: variant| date| time| information)|built at|apk size(?: in bytes)?|application id|package(?: name| id)|license|sha(?:-?256)?|checksum|version code|versioncode|artifact|apk signature|jvm tests|android lint|required size|full changelog)\s*:""", RegexOption.IGNORE_CASE)
    val generatedLine = Regex("""\s+by\s+@\S+\s+in\s+https?://""", RegexOption.IGNORE_CASE)
    val publicNotes = mutableListOf<String>()
    val fallback = mutableListOf<String>()
    var inPublic = false
    var foundPublic = false
    var blocked = false
    var fenced = false
    for (raw in body.lineSequence()) {
        val line = raw.trim()
        if (line.startsWith("\u0060\u0060\u0060") || line.startsWith("~~~")) {
            fenced = !fenced
            continue
        }
        if (fenced) continue
        val section = heading.matchEntire(line)?.groupValues?.get(1)?.replace("**", "")?.trim()
        if (section != null) {
            inPublic = publicHeading.matches(section)
            foundPublic = foundPublic || inPublic
            blocked = blockedHeading.containsMatchIn(section)
            continue
        }
        if (blocked) continue
        val feature = bullet.matchEntire(line)?.groupValues?.get(1)
            ?.replace("**", "")?.replace("__", "")?.replace("\u0060", "")?.trim() ?: continue
        if (feature.isBlank() || technicalLine.containsMatchIn(feature) ||
            generatedLine.containsMatchIn(feature) || feature.startsWith("https://") ||
            feature.startsWith("http://")) continue
        if (inPublic) publicNotes.add(feature)
        else fallback.add(feature)
    }
    return (if (foundPublic) publicNotes else fallback).distinct().take(20)
}

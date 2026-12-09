package org.tamizhedge.app

import java.time.LocalDate

// A short-lived reference is for questions only. It can never supply an ID for writes.
data class Focus(val id:Int, val version:Int, val at:Long)
data class Turn(val answer:Reply, val key:String?=null, val focus:Focus?=null)

private val regionalWords = mapOf(
    "எவிட" to "எங்கே", "எவிடே" to "எங்கே", "எவிடை" to "எங்கே",
    "எங்கண" to "எங்கே", "எங்கிட்டு" to "எங்கே", "எங்குங்க" to "எங்கே",
    "எங்கய்யா" to "எங்கே", "எங்கேங்க" to "எங்கே", "எங்கின" to "எங்கே",
    "அடுத்தாப்ல" to "next", "அடுத்ததா" to "next",
    "எம்பூட்டு" to "count", "எம்முட்டு" to "count", "எவ்வளவு" to "count",
    "எத்தின" to "count", "எத்தினை" to "count", "எத்தன" to "count",
    "எவ்ளவு" to "count", "மிச்சமிருக்கு" to "remaining", "மீதியிருக்கு" to "remaining",
    "எத்தர" to "count", "எத்தனைங்க" to "count", "எத்தனையிருக்கு" to "count",
    "engittu" to "எங்கே", "engana" to "எங்கே", "evide" to "எங்கே",
    "engunga" to "எங்கே", "engainga" to "எங்கே", "engayya" to "எங்கே",
    "embuṭṭu" to "count", "embuttu" to "count", "emputtu" to "count",
    "eththana" to "count", "ethinai" to "count", "ethanainga" to "count",
    "evvalavu" to "count", "evvalavunga" to "count", "michcham" to "remaining",
    "baakki" to "remaining", "paaki" to "remaining", "meethi" to "remaining",
    "maathungo" to "move", "maatrungo" to "move", "maathipodu" to "move",
    "maathathe" to "cancel", "venanga" to "cancel", "vendaanga" to "cancel",
    "மாத்தவேணாம்" to "cancel", "மாத்தவேண்டாம்" to "cancel", "மாத்தாதீங்கோ" to "cancel",
    "வேணாமுங்க" to "cancel", "மாற்றாதீங்கோ" to "cancel", "மாத்திப்புடு" to "move",
    "மாத்திடுங்கோ" to "move", "மாத்திக்கோங்க" to "move", "மாத்திருங்க" to "move",
    "கொடுத்துப்போட்டேன்" to "delivered", "குடுத்துப்புட்டேன்" to "delivered"
)
fun regionalWord(word:String) = regionalWords[word] ?: word

fun converse(raw:String, stops:List<Stop>, previous:Reply?, focus:Focus?,
             now:Long=System.currentTimeMillis(), today:LocalDate=routeToday()):Turn {
    val text = canonical(raw)
    val pending = previous?.proposal
    val current = focus?.takeIf { now-it.at in 0..120_000 }?.let { f ->
        stops.singleOrNull { it.id==f.id && it.version==f.version }
    }
    if(isReplay(raw)) {
        val r = replay(previous,now,today)
        return Turn(r, focus=if(current!=null && r==previous) focus else null)
    }
    fun fixed(key:String,en:String) = Turn(Reply(en,unsure.ta),key)
    when(text) {
        "வணக்கம்","வணக்கங்க","வணக்கமுங்க","வணக்கங்கள்","வணக்கம் அண்ணா","vanakkam","hello","hi" ->
            return fixed("hello","Hello! Shall I look up your next stop?")
        "help","help me","what can i ask","உதவி","உதவி வேண்டும்","எனக்கு உதவி வேண்டும்","எனக்கு உதவி வேணும்","எனக்கு உதவிவேண்டும்","udhavi" ->
            return fixed("help","Ask about an address, a time or the remaining stops.")
        "thanks","thank you","நன்றி","ரொம்ப நன்றி","nandri" ->
            return fixed("thanks","You're welcome. Anything else?")
    }
    val standard = decide(text,stops,pending,now,today)
    if(standard==cancelled) return Turn(cancelled,"no")
    if(standard.save || standard.proposal!=null) return Turn(standard)
    val ids = Regex("[0-9]+").findAll(text).map { it.value }.toList()
    val words = text.split(" ")
    fun any(vararg options:String) = options.any { it in words }
    val time = any("time","when","mani","manikku","neram","eppo","எப்ப","எப்போ","எப்போது","நேரம்","மணி","மணிக்கு","மணிக்கி","மணிக்குங்க","மணியளவில்")
    val who = any("who","recipient","yaar","yaaru","yaarukku","யார்","யாரு","யாருக்கு","ஆருக்கு","ஆர்","யாரிடம்","யார்கிட்ட","யாரிட்ட","பெயர்")
    val later = text.startsWith("அதுக்கப்புற") || text.startsWith("அதற்கு அடுத்து") ||
        text.startsWith("அதுக்கு அப்புற") || text.startsWith("அதுக்கு பிறகு") ||
        text.startsWith("அதுக்குப் பிறகு") || text.startsWith("அடுத்ததுக்கு அடுத்து") ||
        text in setOf("then","after that","what about after that","next one","athukku appuram","appuram","பிறகு","அப்புறம்")
    val here = text in setOf("where is that","where is it","அது எங்கே","அது எங்க","அது எங்கை","அந்த முகவரி","அதே முகவரி","adhu enga","adhu எங்கே")
    val selection = any("next","அடுத்த","அடுத்து","அடுத்தது")
    val queue=stops.filter { it.status=="Assigned" && (it.day.isEmpty() || it.day<=today.toString()) }.sortedBy { it.window }
    fun lookup(stop:Stop,what:String):Turn {
        // Never speak an invented name, location or time for a changed dispatch record.
        val fixture=demoStops.singleOrNull { it.id==stop.id }
        if(fixture==null || stop.name!=fixture.name || stop.window!=fixture.window || stop.area!=fixture.area)
            return Turn(unsure,"unclear")
        val en=when(what){
            "time" -> "#${stop.id} · Scheduled for ${stop.window}"
            "who" -> "#${stop.id} · For ${stop.name}"
            else -> "#${stop.id} · ${stop.name}, ${stop.area} · ${stop.window} · ${stop.status}"
        }
        return Turn(Reply(en,unsure.ta),what+stop.id,Focus(stop.id,stop.version,now))
    }
    if(time || who || later || here) {
        if(ids.size>1 || ids.any{it.length!=2} || (time && who) ||
            any("move","tomorrow","delivered","reschedule","not","no","இல்லை","நாளை") ||
            text.contains("மாத்த") || text.contains("மாற்ற") || (later && ids.isNotEmpty())) return Turn(unsure,"unclear")
        val stop = when {
            later && current!=null && current in queue -> queue.getOrNull(queue.indexOf(current)+1)
                ?: return fixed("end","That is the last stop today.")
            later -> null
            ids.isNotEmpty() -> stops.singleOrNull{it.id==ids.first().toIntOrNull()}
            selection -> queue.firstOrNull()
            else -> current
        } ?: return fixed("focus","Which order? Say the order number.")
        return lookup(stop,if(time)"time" else if(who)"who" else "place")
    }
    if(standard==unsure)return Turn(unsure,"unclear")
    if(standard.en.contains("assigned stops left"))return Turn(standard,"count"+queue.size)
    if(standard.en.startsWith("#")){
        val id = standard.en.substringAfter("#").substringBefore(" ").toIntOrNull()
        stops.singleOrNull{it.id==id}?.let{return lookup(it,"place")}
    }
    return Turn(standard)
}

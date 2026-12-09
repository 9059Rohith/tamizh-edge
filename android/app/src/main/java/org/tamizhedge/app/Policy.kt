package org.tamizhedge.app

import java.text.Normalizer
import java.time.LocalDate
import java.time.ZoneId

fun routeToday():LocalDate=LocalDate.now(ZoneId.of("Asia/Kolkata"))
data class Stop(val id:Int,val name:String,val area:String,val window:String,val status:String,val day:String,val version:Int)
data class Proposal(val id:Int,val version:Int,val day:String?,val created:Long=System.currentTimeMillis())
data class Reply(val en:String,val ta:String,val proposal:Proposal?=null,val save:Boolean=false)
val areas=mapOf(42 to "காந்திபுரம்",24 to "ஆர் எஸ் புரம்",44 to "பீளமேடு",45 to "சாய்பாபா காலனி",46 to "ஹோப் காலேஜ்")
val nums=mapOf(42 to "நாற்பத்து இரண்டு",24 to "இருபத்து நான்கு",44 to "நாற்பத்து நான்கு",45 to "நாற்பத்து ஐந்து",46 to "நாற்பத்து ஆறு")
val demoStops=listOf(Stop(42,"Kumar","Gandhipuram","10:40","Assigned","",1),Stop(24,"Revathi","RS Puram","11:20","Assigned","",1),Stop(44,"Manikandan","Peelamedu","12:15","Assigned","",1),Stop(45,"Sundar","Saibaba Colony","09:15","Delivered","",1),Stop(46,"Jeeva","Hope College","09:45","Delivered","",1))
val unsure=Reply("Please repeat the order number or choose a stop.","தயவு செய்து ஆர்டர் எண்ணை மீண்டும் சொல்லுங்கள்.")
val cancelled=Reply("No changes made.","எந்த மாற்றமும் செய்யவில்லை.")
val saved=Reply("Saved on this phone. Waiting for sync.","இந்த கைபேசியில் சேமிக்கப்பட்டது.")
fun decide(input:String,stops:List<Stop>,old:Proposal?,now:Long=System.currentTimeMillis(),today:LocalDate=routeToday()):Reply{
    val text=Normalizer.normalize(input,Normalizer.Form.NFC).lowercase().replace(Regex("[?!.,#]")," ").replace(Regex("\\s+")," ").trim()
    fun has(vararg terms:String)=terms.any { text.contains(it) }
    val active=stops.filter{it.status=="Assigned" && (it.day.isEmpty() || it.day<=today.toString())}.sortedBy{it.window}
    val proposal=old?.takeIf{now-it.created in 0..120000 && (it.day==null || it.day==today.plusDays(1).toString())}
    if(text.isBlank()) return unsure
    if(has("வேண்டா","வேணா","பண்ணாத","மாற்றாத","செய்யாத","ரத்து","cancel","don't","do not","never","stop","இல்லை வேண்டாம்")||text in listOf("no","இல்லை","வேணாம்"))return cancelled
    if(text in listOf("ஆம்","சரி","உறுதி செய்","ஆம் உறுதி செய்","confirm","yes","ok")){
        if(proposal==null || stops.none{it.id==proposal.id && it.version==proposal.version && it.status=="Assigned"})return cancelled
        return saved.copy(proposal=proposal,save=true)
    }
    if(has("remaining","எத்தன","எவ்வள","ethana","evlo","பாக்கி","மீதம்","எத்தினை","எத்துணை","count")){
        val word=listOf("பூஜ்ஜியம்","ஒன்று","இரண்டு","மூன்று","நான்கு","ஐந்து").getOrNull(active.size)?:return unsure
        return Reply("${active.size} assigned stops left today.","இன்று மீதமுள்ள எண்ணிக்கை $word.")
    }
    val normalized=text.replace(Regex("நாற்பத்[தத]?[ிு]? ?(இரண்டு|ரெண்டு)")," 42 ").replace(Regex("இருபத்[தத]?[ிு]? ?(நான்கு|நாலு)")," 24 ")
        .replace(Regex("நாற்பத்த[ிு] ?(நான்கு|நாலு)")," 44 ").replace("forty two","42").replace("twenty four","24")
    val ids=Regex("[0-9]+").findAll(normalized).map{it.value.toIntOrNull()?:-1}.toList()
    if(ids.size>1)return unsure
    val id=ids.firstOrNull()
    val next=has("next","அடுத்த","அடுத்","adutha","அடுத","முகவரி","எங்கே","எங்க","எங்கை","address")
    val stop=if(id!=null)stops.find{it.id==id}?:return unsure else if(next)active.firstOrNull() else null
    val shift=has("நாளை","நாளக்","naala","tomorrow","நாளைக்கு","நாளைக்கி","நாளக்கி")
    val done=has("delivered","கொடுத்தேன்","குடுத்தேன்","ஒப்படைத்தேன்")
    if(done && shift)return unsure
    if(done||shift||(proposal!=null&&id!=null&&!next)){
        if(stop==null || stop.status!="Assigned" || stop.id !in nums)return unsure
        if(shift && !has("மாற்ற","மாத்த","தள்ளி","மாத்து","move","reschedule","shift","மாற்றி","போடு"))return unsure
        val target=when{done->null;shift->today.plusDays(1).toString();else->proposal?.day}
        val p=Proposal(stop.id,stop.version,target,now)
        val n=nums.getValue(stop.id)
        return if(target==null)Reply("Mark #${stop.id} as delivered?","ஆர்டர் $n கொடுக்கப்பட்டதா?",p)
            else Reply("Move #${stop.id} to $target?","ஆர்டர் $n நாளைக்கு மாற்றவா?",p)
    }
    if(stop!=null && !has("மாற்ற","மாத்த","move","reschedule","deliver","இல்லை","no ")){
        val location=areas[stop.id]?:return unsure
        return Reply("#${stop.id} · ${stop.name}, ${stop.area} · ${stop.window} · ${stop.status}","${nums[stop.id]}. முகவரி $location.")
    }
    return if(next && active.isEmpty()) Reply("No assigned stops left today.","இன்று வேலை முடிந்தது.") else unsure
}

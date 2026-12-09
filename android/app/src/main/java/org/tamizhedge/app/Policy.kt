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
// Normalize the intent without attributing an accent or a region to a person.
private val vocabulary by lazy {
    mapOf(

        "adutha" to "next", "aduthathu" to "next", "aduthadhu" to "next",
        "enga" to "எங்கே", "engae" to "எங்கே", "engai" to "எங்கே",
        "evlo" to "count", "evvalavu" to "count", "ethana" to "count",
        "ethanai" to "count", "ethinai" to "count", "micham" to "remaining",
        "baaki" to "remaining", "meedhi" to "remaining", "naalaikku" to "tomorrow",
        "naaliku" to "tomorrow", "naalaiki" to "tomorrow", "naalai" to "tomorrow",
        "naalaiku" to "tomorrow", "naalaikki" to "tomorrow", "naalikki" to "tomorrow",
        "maathu" to "move", "maathunga" to "move","maathidu" to "move",
        "maaththu" to "move", "maathungainga" to "move","maatrunga" to "move",
        "kuduthuten" to "delivered","koduthuten" to "delivered",
        "vendam" to "cancel","venaam" to "cancel","vendaam" to "cancel",
        "venam" to "cancel","maathadha" to "cancel","rathu" to "cancel",
        "seri" to "சரி","sari" to "சரி","aama" to "ஆம்",
        "மிச்சம்" to "remaining","மீதி" to "remaining","அட்ரஸ்" to "address",
        "அட்ரெஸ்" to "address","அட்ரசு" to "address","விலாசம்" to "address",
        "முகவரியென்ன" to "address","எங்கிட்டு" to "எங்கே","எங்கன" to "எங்கே",
        "எத்தினம்" to "count","எத்தனைங்க" to "count","எவ்ளோ" to "count",
        "எம்புட்டு" to "count","எவ்வளவு" to "count","எத்தினை" to "count",
        "நாளக்கி" to "tomorrow","நாளக்கே" to "tomorrow","நாளைக்கு" to "tomorrow",
        "மாத்துங்க" to "move","மாத்திடு" to "move","மாத்துங்கோ" to "move",
        "மாற்றுங்கோ" to "move","மாத்திப்போடு" to "move","மாற்றவும்" to "move",
        "குடுத்துட்டேன்" to "delivered","கொடுத்திட்டேன்" to "delivered",
        "கொடுத்துவிட்டேன்" to "delivered","ஒப்படைச்சேன்" to "delivered",
        "வேணாங்க" to "cancel","வேணாம்" to "cancel","மாத்தாத" to "cancel")
}
fun canonical(raw:String):String {
    val text=Normalizer.normalize(raw,Normalizer.Form.NFC).lowercase()
        .map { if(it in '௦'..'௯') '0'+(it-'௦') else it }.joinToString("")
        .replace(Regex("[?!.,#;:’]+")," ").replace(Regex("\\s+")," ").trim()
    return text.split(" ").joinToString(" "){vocabulary[it]?:regionalWord(it)}
}
// Only unsupported, read-only phrases may be personalized. Never bind a write or a confirmation.
fun aliasKey(input:String):String? {
    val phrase=canonical(input)
    if(isReplay(phrase) || phrase.length !in 3..90 || phrase.any{it.isDigit()} || phrase=="speech unclear" || phrase=="no speech detected")return null
    if(decide(phrase,demoStops,null)!=unsure || decide(phrase,demoStops,Proposal(42,1,null,0),1).save)return null
    return java.security.MessageDigest.getInstance("SHA-256").digest(phrase.toByteArray())
        .joinToString("") { "%02x".format(it.toInt() and 255) }

}
fun isReplay(text:String)=canonical(text) in setOf("repeat","again","repeat please","திரும்ப சொல்லு","திரும்ப சொல்லுங்க","மறுபடி சொல்லு","மறுபடியும்","மீண்டும்","மீண்டும் சொல்லுங்கள்","thirumba sollu")
fun replay(previous:Reply?,now:Long,today:LocalDate):Reply{
    if(previous==null || previous.save)return unsure
    val p=previous.proposal
    if(p!=null && (now-p.created !in 0..120000 || (p.day!=null && p.day!=today.plusDays(1).toString())))return cancelled
    return previous
}
fun decide(input:String,stops:List<Stop>,old:Proposal?,now:Long=System.currentTimeMillis(),today:LocalDate=routeToday()):Reply{
    val text=canonical(input)
    fun has(vararg terms:String)=terms.any { term ->
        if(term.first() in 'a'..'z') " $text ".contains(" $term ") else text.contains(term)
    }
    val active=stops.filter{it.status=="Assigned" && (it.day.isEmpty() || it.day<=today.toString())}.sortedBy{it.window}
    val proposal=old?.takeIf{now-it.created in 0..120000 && (it.day==null || it.day==today.plusDays(1).toString())}
    if(text.isBlank()) return unsure
    // A two-ID correction is safe only when the negated ID matches the pending one.
    if(proposal!=null){
        val change=Regex("""(?:no|இல்லை|illa) (?:order |ஆர்டர் )?([0-9]{2}) (?:don't change|do not change|don t change) ([0-9]{2})""").matchEntire(text)
        if(change!=null){
            val (replacement,rejected)=change.destructured
            if(rejected.toInt()!=proposal.id || rejected==replacement)return cancelled
            return decide(replacement,stops,proposal,now,today)
        }
    }
    if(has("வேண்டாம்","வேணாம்","வேண்டாங்க","செய்யவேண்டாம்","பண்ணவேணாம்","வேண்டாமுங்க","maathavenam","venam","not","never","dont","don t","no delivery","மாட்டேன்","மாத்தாத","வேண்டா","வேணா","பண்ணாத","மாற்றாத","செய்யாத","ரத்து","cancel","don't","do not","never","stop","இல்லை வேண்டாம்")||text in listOf("no","இல்லை","வேணாம்"))return cancelled
    if(text in listOf("ஆம்","சரி","உறுதி செய்","ஆம் உறுதி செய்","confirm","yes","ok")){
        if(proposal==null || stops.none{it.id==proposal.id && it.version==proposal.version && it.status=="Assigned"})return cancelled
        return saved.copy(proposal=proposal,save=true)
    }
    if(has("நேற்று","நாளை மறுநாள்","நாளைமறுநாள்","மறுநாள்","yesterday","day after","next week","இன்னைக்கு","today") && has("tomorrow","நாளை","delivered","move","மாற்ற","மாத்த"))return unsure
    if(has("remaining","எத்தன","எவ்வள","ethana","evlo","பாக்கி","மீதம்","எத்தினை","எத்துணை","count")){
        val word=listOf("பூஜ்ஜியம்","ஒன்று","இரண்டு","மூன்று","நான்கு","ஐந்து").getOrNull(active.size)?:return unsure
        return Reply("${active.size} assigned stops left today.","இன்று மீதமுள்ள எண்ணிக்கை $word.")
    }
    val normalized=text.replace(Regex("நாற்பத்[தத]?[ிு]? ?(இரண்டு|ரெண்டு)")," 42 ").replace(Regex("இருபத்[தத]?[ிு]? ?(நான்கு|நாலு)")," 24 ")
        .replace(Regex("நாற்பத்த[ிு] ?(நான்கு|நாலு)")," 44 ").replace("forty two","42").replace("twenty four","24")
    val ids=Regex("[0-9]+").findAll(normalized).map{it.value.toIntOrNull()?:-1}.toList()
    if(ids.size>1 || Regex("[0-9]{3,}").containsMatchIn(normalized))return unsure
    val id=ids.firstOrNull()
    val next=has("next","அடுத்த","அடுத்","adutha","அடுத","முகவரி","எங்கே","எங்க","எங்கை","address")
    val stop=if(id!=null)stops.find{it.id==id}?:return unsure else if(next)active.firstOrNull() else null
    val shift=has("நாளை","நாளக்","naala","tomorrow","நாளைக்கு","நாளைக்கி","நாளக்கி")
    val done=has("delivered","கொடுத்தேன்","குடுத்தேன்","ஒப்படைத்தேன்")
    if(done && (shift || has("move","மாற்ற","மாத்த","reschedule")))return unsure
    if((done||shift) && (id==null || has("no","இல்லை","இல்ல","illa","illai")))return unsure
    if(proposal!=null && id!=null && !done && !shift && !next){
        val rest=normalized.replace(Regex("[0-9]+")," ").trim().split(Regex("\\s+"))
        if(rest.any{it !in setOf("","இல்லை","இல்ல","no","illa","illai","order","ஆர்டர்","number","எண்","instead","அல்ல")})return unsure
    }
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

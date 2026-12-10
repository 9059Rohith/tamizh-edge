package org.tamizhedge.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Debug
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import org.json.JSONObject
import java.nio.*
import kotlin.math.*

val pine=Color(0xff14634f)
val mint=Color(0xffd9f1e4)
val peach=Color(0xffffe4ca)
val lilac=Color(0xffe9e4ff)
val gold=Color(0xffffebaf)
val bg=Color(0xfffffbf2)
val surface=Color.White
val stroke=Color(0xffcfdfd4)
val muted=Color(0xff465f59)
val ink=Color(0xff173f38)
val amber=Color(0xff845319)
val rounded=RoundedCornerShape(26.dp)
val examples=listOf("Next address","How many remain?","Move #42 to tomorrow","Correction · #24","Confirm","Don’t change it")
class MainActivity:ComponentActivity(){
    private val store by lazy{Store.get(this)}
    private val ears by lazy{Ears(applicationContext)}
    private val voice by lazy{Voice(applicationContext)}
    private var tab by mutableIntStateOf(0)
    private var busy by mutableStateOf("")
    private var heard by mutableStateOf("")
    private var reply by mutableStateOf<Reply?>(null)
    private var stops by mutableStateOf(listOf<Stop>())
    private var entries by mutableStateOf(listOf<Entry>())
    private var metrics by mutableStateOf("")
    private var message by mutableStateOf("")
    private var linked by mutableStateOf(false)
    private var last by mutableStateOf("Never")
    private var keyboard by mutableStateOf(false)
    private var samples by mutableStateOf(false)
    private var lite by mutableStateOf(true)
    private var ready by mutableStateOf(false)
    private var refreshJob:Job?=null
    @Volatile private var interrupted=false
    private var focus:Focus?=null
    private val styles=listOf("Standard","Conversational","Respectful")
    private var style by mutableIntStateOf(0)
    private var showSpeech by mutableStateOf(false)
    private val dialogue by lazy { JSONObject(assets.open("dialogue.json").bufferedReader().use{it.readText()}) }
    private fun chooseStyle(id:Int){
        style=id
        getSharedPreferences("voice",MODE_PRIVATE).edit().putInt("style",id).apply()
    }
    @Composable private fun SamplePicker(){
        var section by remember { mutableIntStateOf(0) }
        val rows=when(section){
            0 -> examples.mapIndexed { i,s -> i to s }
            1 -> listOf(6 to "Coimbatore · Where next?",7 to "Madurai · How many?",8 to "Chennai · Where next?",
                22 to "Kanyakumari · Where next?",18 to "Nellai · Where next?",11 to "Jaffna · Where next?",
                12 to "Batticaloa · How many?",19 to "Polite request",25 to "Count, please")
            else -> listOf(16 to "Hello",17 to "Help",0 to "Find next stop",14 to "Who is it for?",15 to "What time?",13 to "After that?")
        }
        AlertDialog(onDismissRequest={samples=false},title={Text("Try Tamil")},text={
            Column{
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    listOf("Route","Regional","Chat").forEachIndexed { i,t ->
                        TextButton({section=i}){Text(t,color=if(section==i)pine else muted)}
                    }
                }
                Text(if(section==1)"Regional wording prompts for testing. Synthetic voice, not recorded accents." else "Listen to a synthetic request, then hear the offline reply.",fontSize=13.sp,lineHeight=18.sp,color=muted)
                Column(Modifier.heightIn(max=340.dp).verticalScroll(rememberScrollState(section))){
                    rows.forEach { (id,label) ->
                        Text(label,modifier=Modifier.fillMaxWidth().clickable(enabled=busy.isEmpty()){turn(clip=id)}.padding(vertical=13.dp),fontSize=15.sp)
                        HorizontalDivider(color=stroke)
                    }
                }
            }
        },confirmButton={TextButton({samples=false}){Text("Close")}})
    }
    private val phrases by lazy { getSharedPreferences("local_read_only_phrases",MODE_PRIVATE) }
    private var teachable by mutableStateOf(false)
    private fun teach(action:String) {
        if(busy.isNotEmpty() || action !in setOf("next","count"))return
        val key=aliasKey(heard)?:return
        phrases.edit().putString(key,action).apply()
        teachable=false
        turn(heard)
    }
    private val permission=registerForActivityResult(ActivityResultContracts.RequestPermission()){ok->
        if(ok)turn() else message="Microphone permission is off. Try a sample or the keyboard."
    }
    private var mounted=false
    private val launchStart=android.os.SystemClock.elapsedRealtime()
    private var drawn=false
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.WHITE, android.graphics.Color.WHITE)
        )
        style=getSharedPreferences("voice",MODE_PRIVATE).getInt("style",0).coerceIn(0,2)
        val am=getSystemService(android.app.ActivityManager::class.java)
        lite=BuildConfig.COMPACT || am.isLowRamDevice || android.app.ActivityManager.MemoryInfo().also{am.getMemoryInfo(it)}.totalMem<4200L*1024*1024

        // Let the window receive focus before Compose measures the route on cold starts.
        val splash=android.widget.ImageView(this).apply{
            setBackgroundColor(0xfffffbf2.toInt())
            setImageResource(R.drawable.logo)
            scaleType=android.widget.ImageView.ScaleType.CENTER
            contentDescription="Opening Tamizh Edge"
        }
        setContentView(splash)
        // Multi-window activities may be visible without ever gaining focus.
        splash.postDelayed({mountScreen()},600)
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){
        super.onWindowFocusChanged(hasFocus)
        if(hasFocus && !mounted)window.decorView.post { mountScreen() }
    }
    private fun mountScreen(){
        if(mounted || isDestroyed || isFinishing)return
        mounted=true
        setContent{MaterialTheme(colorScheme=lightColorScheme(primary=pine,background=bg,surface=surface,onSurface=ink,onPrimary=Color.White,secondary=pine,primaryContainer=mint,onPrimaryContainer=ink,secondaryContainer=lilac,onSecondaryContainer=ink,surfaceContainerHigh=bg,onSurfaceVariant=muted,outline=muted)){
            Surface(Modifier.fillMaxSize(),color=bg,contentColor=ink){ Screen() }
            if(ready && !drawn)LaunchedEffect(Unit){
                withFrameNanos { }
                drawn=true
                reportFullyDrawn()
                Log.i("Tamizh","routeReadyMs="+(android.os.SystemClock.elapsedRealtime()-launchStart))
            }
        }}
    }
    override fun onStart(){
        super.onStart()
        refreshJob=lifecycleScope.launch {
            delay(120)
            while(isActive){
                refresh()
                ready=true
                delay(if(entries.any { it.state=="pending" }) 1800L else 10000L)
            }
        }
    }
    override fun onStop(){
        refreshJob?.cancel()

        interrupted=true; ears.listening=false;focus=null
        reply=null
        super.onStop()
    }
    private suspend fun refresh(){
        val (a,b)=withContext(Dispatchers.IO){store.stops() to store.dao.all()}
        stops=a;entries=b;linked=store.linked;last=store.last
    }
    private fun network(job:()->Unit){
        if(busy!="")return
        lifecycleScope.launch{
            busy="Syncing";message=""
            try{withContext(Dispatchers.IO){job()};refresh();message="Updated successfully";reply=null;focus=null}
            catch(e:Exception){message=e.message?.take(100)?:"Could not connect"}
            finally{busy=""}
        }
    }
    private fun cached(txt:String):ShortArray{
        val index=JSONObject(assets.open("prompts/index.json").bufferedReader().use{it.readText()})
        val bytes=assets.open("prompts/"+index.getString(txt)).use{it.readBytes()}
        return ShortArray(bytes.size/2).also{ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it)}
    }
    private fun turn(typed:String?=null,clip:Int?=null){
        if(!ready){message="Loading the route. Please try again.";return}
        if(busy=="Listening"){ears.listening=false;busy="Recognizing";return}
        if(busy!="")return
        if(typed==null && clip==null && checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            permission.launch(Manifest.permission.RECORD_AUDIO);return
        }
        interrupted=false
        val previous=reply
        val old=previous?.proposal
        lifecycleScope.launch{
            busy=if(typed!=null)"Checking" else "Recognizing"
            message="";metrics="";keyboard=false;samples=false
            try{
                val start=System.nanoTime()
                val input=typed?:withContext(Dispatchers.Default){
                    ears.listening=clip==null
                    ears.recognize(clip){runOnUiThread{busy="Listening"}}
                }
                if(interrupted)return@launch
                val decoded=System.nanoTime()
                heard=input.ifBlank{"No speech detected"}
                var result=converse(input,stops,previous,focus)
                val plain=result.answer
                val key=if(plain==unsure && old==null)aliasKey(input) else null
                val learned=key?.let{phrases.getString(it,null)}
                teachable=key!=null && learned==null
                if(learned=="next" || learned=="count")result=converse(checkNotNull(learned),stops,null,null)
                focus=result.focus
                val choices=result.key?.let{dialogue.getJSONArray(it)}
                var answer=if(choices==null)result.answer else result.answer.copy(ta=choices.getString(if(choices.length()==1)0 else style))
                if(answer.save){
                    try {
                        withContext(Dispatchers.IO){store.save(checkNotNull(answer.proposal))}
                    } catch(e:android.database.sqlite.SQLiteFullException){
                        reply=null
                        message="Storage full. No new change saved. Free space and check Sync."
                        return@launch
                    }
                    answer=if(store.demo)Reply("Practice saved locally · no server change","இது பயிற்சி மட்டும்.") else saved
                    refresh()
                }
                reply=answer
                busy="Preparing reply"
                var mode=if(lite)"Cached" else "Neural"
                val pcm=withContext(Dispatchers.Default){
                    if(lite)cached(answer.ta) else try{voice.synthesize(answer.ta)}catch(e:Exception){
                        Log.e("Tamizh","TTS fallback",e);mode="Cached fallback";cached(answer.ta)
                    }
                }
                if(interrupted)return@launch
                val elapsed=(System.nanoTime()-decoded)/1000000
                val mem=withContext(Dispatchers.IO){Debug.getPss()/1024}
                metrics="$mode · ${(decoded-start)/1000000} + ${elapsed} ms · $mem MiB PSS"
                Log.i("Tamizh","source=${if(clip!=null)"fixture-$clip" else if(typed!=null)"keyboard" else "mic"} inputMs=${(decoded-start)/1000000} replyMs=$elapsed samples=${pcm.size} pssMiB=$mem mode=$mode")
                busy="Speaking"
                withContext(Dispatchers.IO){play(pcm){interrupted}}
            }catch(e:Exception){
                Log.e("Tamizh","Turn failed",e)
                reply=null;message="Could not finish. Check Sync before retrying."
            }finally{busy="";ears.listening=false}
        }
    }
    @Composable private fun Screen(){
        Column(Modifier.fillMaxSize().background(bg).safeDrawingPadding()){
            Row(Modifier.fillMaxWidth().padding(20.dp,14.dp),verticalAlignment=Alignment.CenterVertically){
                Bars()
                Text("Tamizh Edge",fontSize=25.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(start=9.dp).weight(1f))
                Box(Modifier.size(8.dp).background(if(linked)pine else amber,CircleShape))
                Text(if(linked)"Connected account" else "Offline demo",fontSize=12.sp,color=muted,modifier=Modifier.padding(start=6.dp))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState(tab)).padding(horizontal=20.dp)){
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().clip(rounded).background(listOf(mint, peach, lilac)[tab]).padding(18.dp),
                    verticalAlignment=Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(listOf("வணக்கம்", "இன்றைய பயணம்", "செயல்பாடுகள்")[tab],
                            color=pine, fontWeight=FontWeight.Bold, fontSize=16.sp)
                        Text(listOf("Voice dispatch","Route 07","Sync center")[tab],
                            fontSize=28.sp, lineHeight=33.sp, fontWeight=FontWeight.ExtraBold)
                        Text(if(tab==0) "Route 07  ·  Coimbatore" else if(tab==1) "Coimbatore  ·  ${stops.size} stops"
                             else "Review changes on this phone.", color=muted, fontSize=14.sp)
                    }
                    Image(painterResource(R.drawable.pippin_garden), null,
                        Modifier.size(if(tab==0) 82.dp else 64.dp).clip(CircleShape), contentScale=ContentScale.Crop)
                }
                if(linked && tab==0)Text("Saved route · $last · Check Sync for updates",color=amber,fontSize=12.sp)
                if(message.isNotEmpty())Text(message,color=amber,fontSize=14.sp,modifier=Modifier.padding(top=8.dp))
                when(tab){0->Assistant();1->Route();else->Sync()}
                Spacer(Modifier.height(14.dp))
            }
            HorizontalDivider(color=stroke)
            Row(Modifier.fillMaxWidth().background(Color.White)){
                listOf(Glyph.Mic,Glyph.LocationOn,Glyph.Sync).forEachIndexed{i,icon->
                    val color=if(tab==i)pine else muted
                    Column(Modifier.weight(1f).clickable{if(busy!="Listening")tab=i}.padding(top=10.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Icon(icon,null,tint=color,modifier=Modifier.clip(CircleShape).background(if(tab==i) mint else Color.Transparent).padding(horizontal=15.dp,vertical=3.dp))
                        Text(listOf("Voice","Route","Sync")[i],fontSize=12.sp,color=color,modifier=Modifier.padding(vertical=3.dp))
                        Spacer(Modifier.height(3.dp).width(65.dp).background(if(tab==i)pine else Color.Transparent))
                    }
                }
            }
        }
    }
    @Composable private fun Assistant(){
        val a=reply
        val has=a!=null
        val size=if(has) 86.dp else if(resources.configuration.screenHeightDp<740) 112.dp else 148.dp
        Column(Modifier.fillMaxWidth().padding(top=12.dp).clip(rounded).background(surface).padding(14.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.size(size).clip(CircleShape).clickable{turn()},contentAlignment=Alignment.Center){
                Ring(busy=="Listening")
                Icon(if(busy=="Listening")Glyph.Stop else Glyph.MicNone,"Speak Tamil",tint=Color.White,modifier=Modifier.size(if(has)30.dp else 42.dp))
            }
            Text(when(busy){""->"Tap to speak";"Listening"->"Listening · tap to stop";else->busy},fontWeight=FontWeight.SemiBold,fontSize=19.sp)
            if(has){
                Text(heard,fontSize=13.sp,color=muted,modifier=Modifier.padding(top=10.dp))
                Text(a!!.ta,color=pine,fontSize=16.sp,lineHeight=23.sp,modifier=Modifier.padding(top=5.dp))
                Text(a.en,fontSize=15.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=5.dp))
                if(metrics.isNotEmpty())Text("Input + reply · "+metrics,fontSize=12.sp,color=muted,modifier=Modifier.padding(top=4.dp))
                if(teachable && busy.isEmpty()){
                    Text("Remember this phrase on this phone?",fontSize=14.sp,color=muted)
                    Row {
                        TextButton({teach("next")}){Text("Next address")}
                        TextButton({teach("count")}){Text("Remaining count")}
                    }
                }
                if(a.proposal==null && !teachable)Row{
                    TextButton({turn("repeat")},enabled=busy==""){Text("Hear again")}
                    if(focus!=null){
                        TextButton({turn("who")},enabled=busy==""){Text("Who?")}
                        TextButton({turn("time")},enabled=busy==""){Text("When?")}
                        TextButton({turn("after that")},enabled=busy==""){Text("Then?")}
                    }
                }
                if(a.proposal!=null)Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                    Button(enabled=busy.isEmpty(),onClick={turn("confirm")}){Text("Confirm")}
                    OutlinedButton(enabled=busy.isEmpty(),onClick={turn("cancel")}){Text("Cancel")}
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top=16.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Chip("Keyboard",Glyph.Keyboard,Modifier.weight(1f)){keyboard=!keyboard;samples=false}
            Chip("Try Tamil",Glyph.GraphicEq,Modifier.weight(1f)){samples=!samples;keyboard=false}
        }
        if(keyboard){
            var draft by remember{mutableStateOf("")}
            OutlinedTextField(draft,{draft=it},label={Text("Tamil or English command")},singleLine=true,trailingIcon={IconButton({turn(draft)},enabled=busy==""&&draft.isNotBlank()){Icon(Glyph.Send,"Send")}},modifier=Modifier.fillMaxWidth().padding(top=8.dp))
        }
        TextButton({showSpeech=true},enabled=busy.isEmpty(),modifier=Modifier.fillMaxWidth()){
            Text("Speech options  ·  "+styles[style],fontSize=13.sp)
        }
        if(showSpeech)AlertDialog(onDismissRequest={showSpeech=false},
            title={Text("Tamil replies")},text={
                Column(Modifier.verticalScroll(rememberScrollState())){
                    Text("Choose wording, independent of accent. All varieties share one Tamil voice.",color=muted)
                    styles.forEachIndexed { i,label ->
                        Row(Modifier.fillMaxWidth().clickable{chooseStyle(i)},verticalAlignment=Alignment.CenterVertically){
                            RadioButton(style==i,{chooseStyle(i)})
                            Column{Text(label);Text(listOf("சொல்லுங்கள்","சொல்லுங்க","சொல்லுங்கோ")[i],color=pine)}
                        }
                    }
                    if(!BuildConfig.COMPACT) Row(verticalAlignment=Alignment.CenterVertically){
                        Text("Live neural voice",Modifier.weight(1f));Switch(!lite,{lite=!it})
                    }
                    Text("Pauses end a turn automatically. Tap the mic to stop earlier.",color=muted,fontSize=13.sp)
                }
            },confirmButton={TextButton({showSpeech=false}){Text("Done")}})
        if(samples)SamplePicker()
        val next=stops.sortedBy{it.window}.firstOrNull{it.status=="Assigned" && (it.day.isEmpty()||it.day<=routeToday().toString())}
        Spacer(Modifier.height(18.dp))
        if(next!=null)StopCard(next,true){tab=1}
        else Text("No assigned stops for today",color=muted)
        if(has && linked)Row{
            TextButton({network{store.feedback("helpful")}}){Text("Helpful")}
            TextButton({network{store.feedback("wrong_words")}}){Text("Misheard")}
            TextButton({network{store.feedback("wrong_answer")}}){Text("Wrong reply")}
        }
    }
    @Composable private fun Route(){
        Text(if(linked)"Snapshot · $last" else "Practice orders · never sent to a server",color=muted,fontSize=13.sp,modifier=Modifier.padding(vertical=14.dp))
        var selected by remember{mutableIntStateOf(0)}
        stops.sortedBy{it.status!="Assigned"}.forEach{stop->
            StopCard(stop,false){selected=if(selected==stop.id)0 else stop.id}
            if(selected==stop.id && stop.status=="Assigned")Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Button({tab=0;turn("move ${stop.id} tomorrow")},enabled=busy==""){Text("Move to tomorrow",fontSize=13.sp)}
                OutlinedButton({tab=0;turn("delivered ${stop.id}")},enabled=busy==""){Text("Delivered",fontSize=13.sp)}
            }
            Spacer(Modifier.height(10.dp))
        }
    }
    @Composable private fun Sync(){
        var base by remember{mutableStateOf(store.url.ifEmpty{"http://10.0.2.2:18765"})}
        var pass by remember{mutableStateOf("")}
        var form by remember(linked){mutableStateOf(!linked)}
        var legal by remember{mutableStateOf(false)}
        Spacer(Modifier.height(15.dp))
        Text(if(linked)"Last sync · $last" else "Practice mode · local only",color=pine,fontWeight=FontWeight.Bold)
        if(linked)Row{
            Button({network{store.sync()}},enabled=busy==""){Text("Sync now")}
            TextButton({form=!form}){Text("Sign in")}
            TextButton({network{store.disconnect()};form=true}){Text("Disconnect")}
        }
        if(form){
            OutlinedTextField(base,{base=it},singleLine=true,label={Text("Dispatch server URL")},modifier=Modifier.fillMaxWidth())
            OutlinedTextField(pass,{pass=it},keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Password),singleLine=true,label={Text("Driver password")},visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
            Button({val key=pass;pass="";network{store.connect(base,key)}},enabled=busy==""&&pass.isNotBlank()){Text("Connect to dispatch")}
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text(if(BuildConfig.COMPACT)"Compact · offline Tamil replies" else "Use cached Tamil replies",modifier=Modifier.weight(1f))
            if(!BuildConfig.COMPACT)Switch(lite,{lite=it})
        }
        Text("Activity · ${entries.size}",fontWeight=FontWeight.Bold,fontSize=19.sp,modifier=Modifier.padding(vertical=10.dp))
        if(entries.isEmpty())Text("No changes on this phone yet.",color=muted)
        entries.take(30).forEach{e->
            val op=JSONObject(e.payload)
            Text("#${op.getInt("order")}  ·  ${op.getString("action")}  ·  ${e.state}",color=if(e.state=="accepted")pine else amber,modifier=Modifier.padding(vertical=8.dp))
            val detail=when(e.state){
                "conflict"->"Order changed elsewhere. Review the latest route."
                "expired"->"Date expired. Select a new date."
                "rejected"->"Assignment unavailable. Check with dispatch."
                else->null
            }
            if(detail!=null)Text(detail,color=muted,fontSize=13.sp)
            HorizontalDivider(color=stroke)
        }
        TextButton({legal=!legal}){Text("Speech models & licenses")}
        if(!linked && entries.isNotEmpty())TextButton({network{store.resetPractice()}}){Text("Reset practice route")}
        TextButton({phrases.edit().clear().apply();message="Personal phrases erased"}){Text("Forget personal phrases")}
        if(legal)Text(listOf("CREDITS.txt","tts-LICENSE.md","third-party.txt").joinToString("\n"){assets.open(it).bufferedReader().use{r->r.readText()}},fontSize=12.sp,lineHeight=18.sp,color=muted)
    }
}

@Composable fun Chip(label:String,icon:ImageVector,mod:Modifier,click:()->Unit){
    Row(mod.heightIn(min=54.dp).clip(rounded).background(if(label=="Keyboard") lilac else peach).clickable(onClick=click),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
        Icon(icon,null,Modifier.size(21.dp),tint=pine);Text(label,fontSize=14.sp,modifier=Modifier.padding(start=8.dp))
    }
}
@Composable fun StopCard(s:Stop,next:Boolean,click:()->Unit){
    Row(Modifier.fillMaxWidth().clip(rounded).background(if(next) gold else surface).border(1.dp,stroke,rounded).clickable(onClick=click).padding(16.dp),verticalAlignment=Alignment.CenterVertically){
        Icon(Glyph.Inventory2,null,Modifier.size(30.dp),tint=pine)
        Column(Modifier.padding(start=13.dp).weight(1f)){
            Text(if(next)"Next delivery" else s.status,fontSize=13.sp,color=if(next)ink else pine,fontWeight=FontWeight.SemiBold)
            Text("Order #${s.id}",fontWeight=FontWeight.Bold,fontSize=20.sp,modifier=Modifier.padding(vertical=3.dp))
            Text("${s.name} · ${s.area}",fontSize=13.sp,color=muted)
            if(s.day!="")Text(s.day,fontSize=12.sp,color=muted)
        }
        Icon(Glyph.Schedule,null,Modifier.size(16.dp),tint=muted)
        Text(s.window,fontSize=14.sp,modifier=Modifier.padding(start=4.dp))
    }
}
@Composable fun Bars(){
    Canvas(Modifier.size(30.dp)){
        listOf(6,14,25,16,8).forEachIndexed{i,h->
            val x=(3+6*i).dp.toPx();val y=h.dp.toPx()/2
            drawLine(pine,Offset(x,center.y-y),Offset(x,center.y+y),3.4.dp.toPx(),StrokeCap.Round)
        }
    }
}
@Composable fun Ring(active:Boolean){
    Canvas(Modifier.fillMaxSize()) {
        val radius = size.minDimension * .45f
        drawCircle(if(active) peach else mint, radius)
        drawCircle(if(active) gold else Color(0xffb9deca), radius * .82f)
        drawCircle(pine, radius * .65f)
    }
}

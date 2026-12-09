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

val lime=Color(0xffbeff2d)
val bg=Color(0xff080c19)
val surface=Color(0xff151b2d)
val stroke=Color(0xff374057)
val muted=Color(0xffadb7cd)
val white=Color(0xfff6f8ff)
val amber=Color(0xffffcd69)
val rounded=RoundedCornerShape(18.dp)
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
    private var lite by mutableStateOf(false)
    private var interrupted=false
    private val permission=registerForActivityResult(ActivityResultContracts.RequestPermission()){ok->
        if(ok)turn() else message="Microphone permission is off. Try a sample or the keyboard."
    }
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(0xff0f1424.toInt())
        )
        val am=getSystemService(android.app.ActivityManager::class.java)
        lite=android.app.ActivityManager.MemoryInfo().also{am.getMemoryInfo(it)}.totalMem<2400L*1024*1024
        lifecycleScope.launch{while(isActive){refresh();delay(1800)}}
        setContent{MaterialTheme(colorScheme=darkColorScheme(primary=lime,background=bg,surface=surface,onSurface=white,onPrimary=bg)){
            Surface(Modifier.fillMaxSize(),color=bg,contentColor=white){ Screen() }
        }}
    }
    override fun onStop(){
        interrupted=true; ears.listening=false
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
            try{withContext(Dispatchers.IO){job()};refresh();message="Updated successfully";reply=null}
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
        if(busy=="Listening"){ears.listening=false;busy="Recognizing";return}
        if(busy!="")return
        if(typed==null && clip==null && checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            permission.launch(Manifest.permission.RECORD_AUDIO);return
        }
        interrupted=false
        val old=reply?.proposal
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
                var answer=decide(input,stops,old)
                if(answer.save){
                    withContext(Dispatchers.IO){store.save(checkNotNull(answer.proposal))}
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
                metrics="$mode · ${elapsed} ms · $mem MiB PSS"
                Log.i("Tamizh","source=${if(clip!=null)"fixture-$clip" else if(typed!=null)"keyboard" else "mic"} inputMs=${(decoded-start)/1000000} replyMs=$elapsed samples=${pcm.size} pssMiB=$mem mode=$mode")
                busy="Speaking"
                withContext(Dispatchers.IO){voice.play(pcm)}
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
                Text("Tamizh Edge",fontSize=21.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(start=9.dp).weight(1f))
                Box(Modifier.size(8.dp).background(if(linked)lime else amber,CircleShape))
                Text(if(linked)"Connected account" else "Offline demo",fontSize=12.sp,color=muted,modifier=Modifier.padding(start=6.dp))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState(tab)).padding(horizontal=20.dp)){
                Spacer(Modifier.height(10.dp))
                Text(listOf("Voice dispatch","Route 07","Sync center")[tab],fontSize=29.sp,fontWeight=FontWeight.Bold,letterSpacing=(-.9).sp)
                Text(if(tab==0)"Route 07  ·  Coimbatore" else if(tab==1)"Coimbatore  ·  ${stops.size} stops" else "Changes stay on this phone until accepted.",color=muted,fontSize=15.sp,modifier=Modifier.padding(top=3.dp))
                if(message.isNotEmpty())Text(message,color=amber,fontSize=14.sp,modifier=Modifier.padding(top=8.dp))
                when(tab){0->Assistant();1->Route();else->Sync()}
                Spacer(Modifier.height(14.dp))
            }
            HorizontalDivider(color=stroke)
            Row(Modifier.fillMaxWidth().background(Color(0xff0f1424))){
                listOf(Glyph.Mic,Glyph.LocationOn,Glyph.Sync).forEachIndexed{i,icon->
                    val color=if(tab==i)lime else muted
                    Column(Modifier.weight(1f).clickable{if(busy!="Listening")tab=i}.padding(top=10.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Icon(icon,null,tint=color)
                        Text(listOf("Voice","Route","Sync")[i],fontSize=12.sp,color=color,modifier=Modifier.padding(vertical=3.dp))
                        Spacer(Modifier.height(3.dp).width(65.dp).background(if(tab==i)lime else Color.Transparent))
                    }
                }
            }
        }
    }
    @Composable private fun Assistant(){
        val a=reply
        val has=a!=null
        val size=if(has)136.dp else if(resources.configuration.screenHeightDp<740)214.dp else 270.dp
        Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.size(size).clip(CircleShape).clickable{turn()},contentAlignment=Alignment.Center){
                Ring(busy.isNotEmpty())
                Icon(if(busy=="Listening")Glyph.Stop else Glyph.MicNone,"Speak Tamil",tint=white,modifier=Modifier.size(if(has)44.dp else 67.dp))
            }
            Text(when(busy){""->"Tap to speak";"Listening"->"Listening · tap to stop";else->busy},fontWeight=FontWeight.SemiBold,fontSize=19.sp)
            if(has){
                Text(heard,fontSize=13.sp,color=muted,modifier=Modifier.padding(top=10.dp))
                Text(a!!.ta,color=lime,fontSize=16.sp,lineHeight=23.sp,modifier=Modifier.padding(top=5.dp))
                Text(a.en,fontSize=15.sp,fontWeight=FontWeight.Bold,modifier=Modifier.padding(top=5.dp))
                if(metrics.isNotEmpty())Text(metrics,fontSize=12.sp,color=muted,modifier=Modifier.padding(top=4.dp))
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
        if(samples){
            Text("Synthetic Tamil audio · runs through local ASR",fontSize=12.sp,color=muted,modifier=Modifier.padding(vertical=8.dp))
            examples.chunked(2).forEachIndexed{i,labels->Row(Modifier.padding(bottom=5.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                labels.forEachIndexed{j,l->Text(l,fontSize=13.sp,lineHeight=17.sp,modifier=Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(surface).clickable(enabled=busy==""){turn(clip=i*2+j)}.padding(10.dp))}
            }}
        }
        val next=stops.firstOrNull{it.status=="Assigned" && (it.day.isEmpty()||it.day<=routeToday().toString())}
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
        var form by remember{mutableStateOf(!linked)}
        var legal by remember{mutableStateOf(false)}
        Spacer(Modifier.height(15.dp))
        Text(if(linked)"Last sync · $last" else "Practice mode · local only",color=lime,fontWeight=FontWeight.Bold)
        if(linked)Row{
            Button({network{store.sync()}},enabled=busy==""){Text("Sync now")}
            TextButton({form=!form}){Text("Sign in")}
            TextButton({network{store.disconnect()};form=true}){Text("Disconnect")}
        }
        if(form){
            OutlinedTextField(base,{base=it},singleLine=true,label={Text("Dispatch server URL")},modifier=Modifier.fillMaxWidth())
            OutlinedTextField(pass,{pass=it},singleLine=true,label={Text("Driver password")},visualTransformation=PasswordVisualTransformation(),modifier=Modifier.fillMaxWidth())
            Button({val key=pass;pass="";network{store.connect(base,key)}},enabled=busy==""&&pass.isNotBlank()){Text("Connect to dispatch")}
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("Use cached Tamil replies",modifier=Modifier.weight(1f));Switch(lite,{lite=it})
        }
        Text("Activity · ${entries.size}",fontWeight=FontWeight.Bold,fontSize=19.sp,modifier=Modifier.padding(vertical=10.dp))
        if(entries.isEmpty())Text("No changes on this phone yet.",color=muted)
        entries.take(30).forEach{e->
            val op=JSONObject(e.payload)
            Text("#${op.getInt("order")}  ·  ${op.getString("action")}  ·  ${e.state}",color=if(e.state=="accepted")lime else amber,modifier=Modifier.padding(vertical=8.dp))
            HorizontalDivider(color=stroke)
        }
        TextButton({legal=!legal}){Text("Speech models & licenses")}
        if(legal)Text(listOf("CREDITS.txt","tts-LICENSE.md","third-party.txt").joinToString("\n"){assets.open(it).bufferedReader().use{r->r.readText()}},fontSize=12.sp,lineHeight=18.sp,color=muted)
    }
}

@Composable fun Chip(label:String,icon:ImageVector,mod:Modifier,click:()->Unit){
    Row(mod.height(46.dp).clip(rounded).background(surface).border(1.dp,stroke,rounded).clickable(onClick=click),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
        Icon(icon,null,Modifier.size(21.dp),tint=lime);Text(label,fontSize=14.sp,modifier=Modifier.padding(start=8.dp))
    }
}
@Composable fun StopCard(s:Stop,next:Boolean,click:()->Unit){
    Row(Modifier.fillMaxWidth().clip(rounded).background(Brush.linearGradient(listOf(Color(0xff1a2133),surface))).border(1.dp,stroke,rounded).clickable(onClick=click).padding(16.dp),verticalAlignment=Alignment.CenterVertically){
        Icon(Glyph.Inventory2,null,Modifier.size(30.dp),tint=lime)
        Column(Modifier.padding(start=13.dp).weight(1f)){
            Text(if(next)"Next delivery" else s.status,fontSize=13.sp,color=if(next)white else lime,fontWeight=FontWeight.SemiBold)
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
            drawLine(lime,Offset(x,center.y-y),Offset(x,center.y+y),3.4.dp.toPx(),StrokeCap.Round)
        }
    }
}
@Composable fun Ring(active:Boolean){
    val phase=if(active)rememberInfiniteTransition(label="pulse").animateFloat(0f,6.283f,infiniteRepeatable(tween(1700,easing=LinearEasing)),label="sound").value else 0f
    Canvas(Modifier.fillMaxSize()){
        val radius=size.width*.375f
        drawCircle(Brush.radialGradient(listOf(Color.Transparent,Color.Transparent,Color(0x26359904),Color.Transparent),center,size.width*.5f))
        val paint=android.graphics.Paint().apply{color=lime.toArgb();strokeCap=android.graphics.Paint.Cap.ROUND;strokeWidth=size.width*.012f;setShadowLayer(size.width*.035f,0f,0f,0xABAEFF00.toInt());isAntiAlias=true}
        repeat(104){i->
            val a=i*2f*PI.toFloat()/104f
            val h=(.035f+.047f*abs(sin(a*9+phase)*cos(a*13))+.115f*abs(cos(2*a)).pow(34f)+if(active).065f*abs(sin(a*5+phase)) else 0f)*size.width
            val v=Offset(cos(a),sin(a));val l=center+v*(radius-h*.47f);val u=center+v*(radius+h*.53f)
            drawContext.canvas.nativeCanvas.drawLine(l.x,l.y,u.x,u.y,paint)
        }
    }
}


package org.tamizhedge.app

import android.content.Context
import androidx.room.*
import androidx.work.*
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit

@Entity data class Entry(@PrimaryKey val key:String,val payload:String,val state:String,val created:Long)
@Entity data class Snapshot(@PrimaryKey val route:String="07",val body:String)
@Dao interface RecordDao{
    @Query("SELECT * FROM Entry ORDER BY created DESC") fun all():List<Entry>
    @Query("SELECT * FROM Snapshot LIMIT 1") fun snapshot():Snapshot?
    @Insert fun add(e:Entry)
    @Insert(onConflict=OnConflictStrategy.REPLACE) fun replace(s:Snapshot)
    @Query("UPDATE Entry SET state=:state WHERE `key`=:key") fun resolve(key:String,state:String)
    @Query("DELETE FROM Entry WHERE state!='pending'") fun clearHistory()
}
@Database(entities=[Entry::class,Snapshot::class],version=1,exportSchema=false)
abstract class EdgeDb:RoomDatabase(){abstract fun records():RecordDao}

class Store private constructor(val ctx:Context){
    companion object{
        @Volatile private var instance:Store?=null
        fun get(context:Context)=instance?:synchronized(this){instance?:Store(context.applicationContext).also{instance=it}}
    }
    private val db=Room.databaseBuilder(ctx,EdgeDb::class.java,"route.db").build()
    val dao=db.records()
    private val prefs=ctx.getSharedPreferences("edge",Context.MODE_PRIVATE)
    val url get()=prefs.getString("server","")?:""
    val linked get()=prefs.contains("token")
    val demo get()=url.isEmpty()
    val last get()=prefs.getString("last","Never")?:"Never"
    fun stops():List<Stop>{
        if(demo){
            val changes=dao.all().filter{it.state=="practice"}.map{JSONObject(it.payload)}
            return demoStops.map { stop ->
                val op=changes.firstOrNull{it.getInt("order")==stop.id}
                if(op==null)stop else stop.copy(
                    status=if(op.getString("action")=="deliver")"Delivered" else "Rescheduled",
                    day=if(op.isNull("day"))stop.day else op.getString("day"),version=stop.version+1)
            }
        }
        val body=dao.snapshot()?.body ?:return emptyList()
        val rows=JSONObject(body).getJSONArray("orders")
        return (0 until rows.length()).map{ i->
            val j=rows.getJSONObject(i)
            Stop(j.getInt("id"),j.getString("recipient"),j.getString("area"),j.getString("window"),j.getString("status"),j.getString("day"),j.getInt("version"))
        }.sortedBy{it.window}
    }
    @Synchronized fun resetPractice(){check(demo);dao.clearHistory()}
    @Synchronized fun save(p:Proposal){
        check(stops().any{it.id==p.id && it.version==p.version && it.status=="Assigned"})
        check(dao.all().none{it.state=="pending" && JSONObject(it.payload).getInt("order")==p.id}){"Already queued"}
        val key=UUID.randomUUID().toString()
        val data=JSONObject().put("key",key).put("order",p.id).put("version",p.version).put("confirmed",true)
            .put("action",if(p.day==null)"deliver" else "reschedule").put("day",p.day?:JSONObject.NULL)
        dao.add(Entry(key,data.toString(),if(demo)"practice" else "pending",System.currentTimeMillis()))
        if(!demo)try{schedule()}catch(_:IllegalStateException){
            // The entry is durable. Manual sync and the next connection can still send it.
        }
    }
    private fun api(path:String,body:String?=null,base:String=url,token:String?=prefs.getString("token",null)):JSONObject{
        val http=URL(base+path).openConnection() as HttpURLConnection
        try{
            http.connectTimeout=5500;http.readTimeout=9000;http.instanceFollowRedirects=false
            if(token!=null)http.setRequestProperty("Authorization","Bearer $token")
            if(body!=null){
                http.doOutput=true;http.requestMethod="POST"
                http.setRequestProperty("Content-Type","application/json")
                http.outputStream.use{it.write(body.toByteArray())}
            }
            if(http.responseCode==401)throw SecurityException("Sign in again")
            check(http.responseCode in 200..299){"Server returned ${http.responseCode}"}
            return JSONObject(http.inputStream.bufferedReader().use{it.readText()})
        }finally{http.disconnect()}
    }
    @Synchronized fun connect(address:String,password:String){
        val base=address.trim().trimEnd('/')
        val u=URL(base)
        require(u.userInfo==null && u.path.isEmpty() && u.query==null && u.ref==null &&
            (u.protocol=="https" || u.protocol=="http" && u.host in setOf("10.0.2.2","127.0.0.1","localhost"))){"Use HTTPS or emulator loopback"}
        require(demo||url==base){"Disconnect from the current server first"}
        val token=api("/v1/login",JSONObject().put("role","driver").put("password",password).toString(),base,null).getString("token")
        val snap=api("/v1/assignments",null,base,token)
        if(demo)dao.clearHistory()
        prefs.edit().putString("token",token).putString("server",base).commit()
        update(snap)
        schedule()
    }
    @Synchronized fun disconnect(){
        require(dao.all().none{it.state=="pending"}){"Sync queued changes before disconnecting"}
        db.clearAllTables()
        prefs.edit().clear().commit()
    }
    private fun update(s:JSONObject){
        dao.replace(Snapshot(body=s.toString()))
        prefs.edit().putString("last",java.time.LocalDateTime.now().toString().take(16).replace("T"," ")).commit()
    }
    @Synchronized fun sync(){
        if(!linked)return
        for(entry in dao.all().filter{it.state=="pending"}.reversed()){
            val answer=api("/v1/operations",entry.payload)
            check(answer.getString("key")==entry.key)
            dao.resolve(entry.key,answer.getString("outcome"))
        }
        update(api("/v1/assignments"))
    }
    fun feedback(kind:String){api("/v1/feedback",JSONObject().put("kind",kind).toString())}
    fun schedule(){
        val job=OneTimeWorkRequestBuilder<RouteWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,10,TimeUnit.SECONDS).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("edge-sync",ExistingWorkPolicy.APPEND_OR_REPLACE,job)
    }
}
class RouteWorker(ctx:Context,params:WorkerParameters):Worker(ctx,params){
    override fun doWork():Result=try{ Store.get(applicationContext).sync();Result.success() }
        catch(e:SecurityException){Result.failure()}catch(e:Exception){ if(runAttemptCount<8) Result.retry() else Result.failure() }
}

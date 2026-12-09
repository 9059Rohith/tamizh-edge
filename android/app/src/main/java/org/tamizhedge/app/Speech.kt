package org.tamizhedge.app

import android.content.Context
import android.media.*
import ai.onnxruntime.*
import com.k2fsa.sherpa.onnx.*
import java.nio.*
import java.util.Random
import org.json.JSONObject
import kotlin.math.*

class Ears(private val context: Context) {
    private val model by lazy {
        val transducer = OnlineTransducerModelConfig(encoder="encoder.int8.onnx",decoder="decoder.int8.onnx",joiner="joiner-ta.int8.onnx")
        OnlineRecognizer(context.assets, OnlineRecognizerConfig(
            featConfig=FeatureConfig(sampleRate=16000,featureDim=80),
            modelConfig=OnlineModelConfig(transducer=transducer,tokens="tokens.txt",numThreads=2,modelType="zipformer2"),
            enableEndpoint=false))
    }
    @Volatile var listening=false
    fun recognize(example:Int?=null, started:()->Unit={}): String {
        val stream=model.createStream("")
        var power=0.0
        var total=0
        fun send(pcm:ShortArray,n:Int){
            total+=n
            stream.acceptWaveform(FloatArray(n){ val v=pcm[it]/32768f; power+=v*v; v },16000)
            while(model.isReady(stream))model.decode(stream)
        }
        try {
            if(example!=null){
                val raw=context.assets.open("examples/clip$example.wav").use{it.readBytes()}
                val pcm=ShortArray((raw.size-44)/2)
                ByteBuffer.wrap(raw,44,raw.size-44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm)
                send(pcm,pcm.size)
            }else{
                val input=AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,
                    max(32000,AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)))
                try {
                    input.startRecording()
                    started()
                    val buf=ShortArray(1600)
                    while(listening && total<192000){
                        val n=input.read(buf,0,buf.size)
                        check(n>0)
                        send(buf,n)
                    }
                }finally{input.release();listening=false}
            }
            if(total<3000 || power/total<0.000001)return ""
            stream.acceptWaveform(FloatArray(16000),16000)
            stream.inputFinished()
            while(model.isReady(stream))model.decode(stream)
            return model.getResult(stream).text.replace(Regex("<?(ta|te|hi|ur)>"),"").trim()
        }finally{stream.release()}
    }
}

class Voice(private val ctx:Context) {
    private val env by lazy { OrtEnvironment.getEnvironment() }
    private val symbols by lazy {
        val a=JSONObject(ctx.assets.open("config.json").bufferedReader().use{it.readText()}).getJSONObject("vocab").getJSONArray("symbols")
        (0 until a.length()).associate { a.getString(it) to it.toLong() }
    }
    private fun session(file:String):OrtSession {
        val fd=ctx.assets.openFd("$file.onnx")
        val buf=fd.use{d-> d.createInputStream().use{it.channel.map(java.nio.channels.FileChannel.MapMode.READ_ONLY,d.startOffset,d.length)}}
        return OrtSession.SessionOptions().use{opt->
            opt.setIntraOpNumThreads(2)
            opt.setMemoryPatternOptimization(false)
            opt.setCPUArenaAllocator(false)
            env.createSession(buf,opt)
        }
    }
    private val encoder by lazy {session("text_encoder")}
    private val decoder by lazy {session("flow_decoder")}
    private val vocoder by lazy {session("vocoder")}
    private fun run(session:OrtSession,vararg args:Pair<String,OnnxTensor>):List<FloatArray>{
        val feeds=args.toMap()
        try{
            return session.run(feeds).use{r->List(r.size()){i->
                val f=(r.get(i) as OnnxTensor).floatBuffer
                FloatArray(f.remaining()).also{f.get(it)}
            }}
        }finally{feeds.values.forEach{it.close()}}
    }
    private fun floats(a:FloatArray,vararg dims:Long)=OnnxTensor.createTensor(env,FloatBuffer.wrap(a),dims)
    private fun id(x:Long)=OnnxTensor.createTensor(env,longArrayOf(x))
    fun synthesize(text:String): ShortArray {
        val txt=java.text.Normalizer.normalize(text.trim(),java.text.Normalizer.Form.NFC)
        require(txt.length in 1..180)
        val ids=LongArray(2*txt.length+1)
        txt.forEachIndexed{i,c->ids[i*2+1]=symbols["c:$c"] ?: 1L}
        val (mean,logw,cond)=run(encoder,"tokens" to OnnxTensor.createTensor(env,arrayOf(ids)),
            "token_lengths" to id(ids.size.toLong()),"language" to id(7),"speaker" to id(14),"style" to id(0))
        var sum=0.0
        val ends=DoubleArray(ids.size){i->sum+=ceil(exp(logw[i].toDouble()))*0.9596; sum}
        val n=sum.toInt()
        require(n in 4..1400)
        val p=n+n%2
        val mu=FloatArray(100*p)
        var k=0
        for (j in 0 until n){
            while(ends[k]<=j)k++
            for(c in 0..99)mu[c*p+j]=mean[c*ids.size+k]
        }
        val mask=FloatArray(p){if(it<n)1f else 0f}
        val rng=Random(44)
        val x=FloatArray(mu.size){rng.nextGaussian().toFloat()*0.667f}
        repeat(4){step->
            val v=run(decoder,"x" to floats(x,1,100,p.toLong()),"mu" to floats(mu,1,100,p.toLong()),
                "mask" to floats(mask,1,1,p.toLong()),"cond" to floats(cond,1,112),
                "t" to floats(floatArrayOf(step/4f),1))[0]
            for(i in x.indices)x[i]+=v[i]*0.25f
        }
        val mel=FloatArray(n*100){i->x[(i/n)*p+i%n]*2.31622293f-2.48624461f}
        val (re,im)=run(vocoder,"mel" to floats(mel,1,100,n.toLong()))
        return inverse(re,im,n)
    }

    // Inverse real FFT, Hann overlap-add with centered 1024-sample frames.
    private fun inverse(a:FloatArray,b:FloatArray,n:Int):ShortArray {
        val y=DoubleArray(1024+256*(n-1)); val w=DoubleArray(y.size)
        val r=DoubleArray(1024);val im=DoubleArray(1024)
        val cs=DoubleArray(1024){cos(2*PI*it/1024)}
        val sn=DoubleArray(1024){sin(2*PI*it/1024)}
        repeat(n){frame->
            for(i in 0..1023){
                val j=Integer.reverse(i) ushr 22
                val t=min(i,1024-i)*n+frame
                r[j]=a[t].toDouble()
                im[j]=b[t].toDouble()*(if(i>512)-1 else 1)
            }
            var len=2
            while(len<=1024){
                for(start in 0..1023 step len)for(i in 0 until len/2){
                    val j=start+i;val k=j+len/2;val t=i*1024/len
                    val u=r[k]*cs[t]-im[k]*sn[t];val v=r[k]*sn[t]+im[k]*cs[t]
                    r[k]=r[j]-u;im[k]=im[j]-v;r[j]+=u;im[j]+=v
                }
                len*=2
            }
            for(i in 0..1023){
                val h=(1-cs[i])*0.5
                val j=frame*256+i
                y[j]+=r[i]*h/1024;w[j]+=h*h
            }
        }
        return ShortArray(y.size-1024){i->(y[i+512]/w[i+512]*32767).roundToInt().coerceIn(-32767,32767).toShort()}
    }
    fun play(samples:ShortArray){
        val track=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(24000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(samples.size*2).setTransferMode(AudioTrack.MODE_STATIC).build()
        try{
            check(track.write(samples,0,samples.size)==samples.size)
            track.play()
            repeat(samples.size/480+25){ if(track.playbackHeadPosition>=samples.size)return; Thread.sleep(20) }
        }finally{track.release()}
    }
}

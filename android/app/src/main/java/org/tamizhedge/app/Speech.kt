package org.tamizhedge.app

import android.content.Context
import android.media.*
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
                play(pcm,16000)
                send(pcm,pcm.size)
            }else{
                val input=AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,
                    max(32000,AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT)))
                try {
                    input.startRecording()
                    started()
                    val buf=ShortArray(1600)
                    val endpoint=PauseDetector()
                    while(listening && total<192000){
                        val n=input.read(buf,0,buf.size)
                        check(n>0)
                        send(buf,n)
                        if(endpoint.accept(buf,n))break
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

fun play(samples:ShortArray,rate:Int=24000,stop:()->Boolean={false}){
        val track=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).setUsage(AudioAttributes.USAGE_MEDIA).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(samples.size*2).setTransferMode(AudioTrack.MODE_STATIC).build()
        try{
            check(track.write(samples,0,samples.size)==samples.size)
            track.play()
            repeat(samples.size/(rate/50)+25){ if(stop() || track.playbackHeadPosition>=samples.size)return; Thread.sleep(20) }
        }finally{track.release()}
    }

package org.tamizhedge.app

import kotlin.math.sqrt

/** 16 kHz, mono PCM. Wait for speech before allowing a trailing pause to end the turn. */
class PauseDetector {
    private var voiced = 0
    private var quiet = 0
    private var peak = 0.0
    fun accept(frame:ShortArray, n:Int):Boolean {
        require(n in 1..frame.size)
        var energy=0.0
        for(i in 0 until n) energy+=frame[i].toDouble()*frame[i]
        val rms=sqrt(energy/n)
        peak=maxOf(rms,peak*0.97)
        if(rms>maxOf(160.0,peak*0.08)){
            voiced+=n
            quiet=0
        }else quiet+=n
        return voiced>=4800 && quiet>=14400
    }
}

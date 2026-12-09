package org.tamizhedge.app
import android.content.Context
class Voice(ctx: Context) {
    fun synthesize(text: String): ShortArray = error("This build uses pre-rendered speech")
}

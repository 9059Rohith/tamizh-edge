package org.tamizhedge.app

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private fun glyph(name:String,path:String)= ImageVector.Builder(name,24.dp,24.dp,24f,24f)
    .addPath(pathData=addPathNodes(path),stroke=SolidColor(Color.White),strokeLineWidth=1.8f,strokeLineCap=StrokeCap.Round,strokeLineJoin=StrokeJoin.Round).build()
object Glyph {
    val Mic=glyph("Mic","M9 5a3 3 0 0 1 6 0v7a3 3 0 0 1 -6 0z M5 11v1a7 7 0 0 0 14 0v-1M12 19v3M9 22h6")
    val MicNone=Mic
    val Sync=glyph("Sync","M4 11a8 8 0 0 1 14 -4l2 2M20 4v5h-5 M20 13a8 8 0 0 1 -14 4l-2 -2M4 20v-5h5")
    val Stop=glyph("Stop","M5 5h14v14H5z")
    val LocationOn=glyph("Location","M12 22Q4 14 4 10a8 8 0 0 1 16 0Q20 14 12 22M9 10a3 3 0 1 0 6 0a3 3 0 1 0 -6 0")
    val Keyboard=glyph("Keyboard","M2 5h20v14H2z M6 9h.2M10 9h.2M14 9h.2M18 9h.2M6 12h.2M10 12h.2M14 12h.2M18 12h.2M8 15h8")
    val GraphicEq=glyph("Audio","M3 9v6M7 6v12M12 2v20M17 6v12M21 9v6")
    val Send=glyph("Send","M2 3L22 12L2 21L6 12zM6 12h16")
    val Inventory2=glyph("Box","M12 2L22 7V17L12 22L2 17V7zM2 7L12 12L22 7M12 12V22M7 4.5l10 5")
    val Schedule=glyph("Clock","M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0M12 6v6l4 2")
}

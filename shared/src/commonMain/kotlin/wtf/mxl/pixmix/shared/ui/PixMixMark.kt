package wtf.mxl.pixmix.shared.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp

/** Same 40-unit drawing as the web client's icon. */
@Composable
fun PixMixMark(modifier: Modifier = Modifier) {
    Canvas(modifier.size(38.dp)) {
        scale(size.minDimension / 40f, pivot = Offset.Zero) {
            val coral = Color(0xFFFF6239)
            drawRoundRect(coral, size = androidx.compose.ui.geometry.Size(40f, 40f), cornerRadius = CornerRadius(12f))
            drawPath(Path().apply {
                moveTo(9f, 29f)
                lineTo(9f, 11f)
                quadraticTo(9f, 9f, 11f, 9f)
                lineTo(21f, 9f)
                cubicTo(33f, 9f, 33f, 27f, 21f, 27f)
                lineTo(15f, 27f)
                lineTo(15f, 31f)
                lineTo(11f, 31f)
                quadraticTo(9f, 31f, 9f, 29f)
                close()
            }, Color.White)
            drawPath(Path().apply {
                moveTo(13f, 22f)
                lineTo(19f, 15f)
                lineTo(23f, 20f)
                lineTo(25f, 18f)
                lineTo(27f, 22f)
                close()
            }, coral)
            drawCircle(coral, 2f, Offset(24f, 14f))
            drawCircle(Color.White, 3f, Offset(29f, 29f))
        }
    }
}

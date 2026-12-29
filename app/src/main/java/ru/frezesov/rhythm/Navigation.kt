package ru.frezesov.rhythm

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

private val dockMargin = 10.dp
private val dockHeight = 66.dp
val dockClearance = dockMargin + dockHeight + 14.dp

@Composable
fun FloatingNavigation(labels: List<String>, current: Int, select: (Int) -> Unit, content: @Composable () -> Unit) {
    val blur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val layer = rememberGraphicsLayer()
    val bg = C.bg
    val glass = if (C.dark) Color(0xFF282835) else Color.White
    val border = if (C.dark) Color.White.copy(.14f) else Color.White
    val shade = if (C.dark) Color.Black else Color(0xFF514570)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().drawWithContent {
            if (blur) {
                // Повторно рисуем тот же слой под стеклом, без снимков экрана и чтения пикселей.
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            } else drawContent()
        }) { content() }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(dockClearance)
            .background(Brush.verticalGradient(listOf(Color.Transparent, bg.copy(.9f)))))
        Box(Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = dockMargin)
            .widthIn(max = 410.dp).fillMaxWidth().height(dockHeight)
            .shadow(13.dp, CircleShape, ambientColor = shade, spotColor = shade)
            .clip(CircleShape).border(1.dp, border, CircleShape)) {
            if (blur) {
                Box(Modifier.matchParentSize().blur(14.dp).drawBehind {
                    translate((size.width - layer.size.width) / 2f, size.height - layer.size.height + dockMargin.toPx()) {
                        drawLayer(layer)
                    }
                })
            }
            Box(Modifier.matchParentSize().background(glass.copy(if (blur) .80f else .99f)))
            Box(Modifier.fillMaxSize().padding(6.dp)) {
                val position by animateFloatAsState(current.toFloat(), spring(.8f, 520f))
                Box(Modifier.fillMaxHeight().fillMaxWidth(1f / labels.size)
                    .graphicsLayer { translationX = position * size.width }
                    .background(C.soft, CircleShape))
                Row(Modifier.fillMaxSize()) {
                    listOf("cards", "calendar", "chart").forEachIndexed { index, icon ->
                        val active = index == current
                        val color by animateColorAsState(if (active) C.accent else C.subtle)
                        Column(Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                            .semantics { selected = active }.clickable(role = Role.Tab) { select(index) },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            val scale by animateFloatAsState(if (active) 1.07f else .96f, spring(.52f, 550f))
                            Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) {
                                Glyph(icon, 22, color, if (active) 2.2f else 1.9f)
                            }
                            Gap(2)
                            Txt(labels[index], 11, color, if (active) 800 else 600,
                                Modifier.fillMaxWidth().padding(horizontal = 5.dp), lines = 1, center = true, fit = true, minSize = 8)
                        }
                    }
                }
            }
        }
    }
}

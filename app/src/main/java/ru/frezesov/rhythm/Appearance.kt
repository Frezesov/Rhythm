package ru.frezesov.rhythm

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

enum class Accent(
    val ru: String, val en: String, val ink: Color, val darkInk: Color,
    val start: Color, val middle: Color, val end: Color
) {
    IRIS("Ирис", "Iris", Color(0xFF6241DC), Color(0xFFB7A7FF),
        Color(0xFF4726BD), Color(0xFF7048ED), Color(0xFFAC84FE)),
    LAGOON("Лагуна", "Lagoon", Color(0xFF007571), Color(0xFF5ADCCF),
        Color(0xFF07516A), Color(0xFF00877F), Color(0xFF36CCAF)),
    SKY("Океан", "Ocean", Color(0xFF185BCF), Color(0xFF85BDFF),
        Color(0xFF143DAD), Color(0xFF256CEA), Color(0xFF50C4FB)),
    BERRY("Малина", "Berry", Color(0xFFB32668), Color(0xFFFF93C0),
        Color(0xFF861C62), Color(0xFFD52F73), Color(0xFFFF8B82)),
    SUNSET("Закат", "Sunset", Color(0xFFB64611), Color(0xFFFFAF78),
        Color(0xFF943239), Color(0xFFD55525), Color(0xFFFFB649))
}

@Composable
fun AccentChooser(accent: Accent, choose: (Accent) -> Unit) {
    Panel {
        Row(Modifier.fillMaxWidth().padding(10.dp, 12.dp)) {
            for (choice in Accent.entries) {
                val picked = accent == choice
                val label = W(choice.ru, choice.en)
                val size by animateFloatAsState(if (picked) 1f else .89f, spring(.65f, 550f))
                Box(Modifier.weight(1f).height(50.dp).clip(CircleShape)
                    .semantics { contentDescription = label; selected = picked }
                    .clickable(role = Role.RadioButton) { choose(choice) }, contentAlignment = Alignment.Center) {
                    Box(Modifier.size(48.dp).graphicsLayer { scaleX = size; scaleY = size }
                        .border(2.dp, if (picked) C.accent else Color.Transparent, CircleShape)
                        .padding(4.dp).background(Brush.linearGradient(listOf(choice.start, choice.middle, choice.end)), CircleShape),
                        contentAlignment = Alignment.Center) {
                        if (picked) Glyph("check", 23, Color.White, 2.6f)
                    }
                }
            }
        }
    }
}

@Composable
fun Modifier.pressScale(source: MutableInteractionSource, amount: Float = .94f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) amount else 1f, spring(.66f, 700f))
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

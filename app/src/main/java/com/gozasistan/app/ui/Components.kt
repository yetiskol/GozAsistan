package com.gozasistan.app.ui

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Speaker

object GozColors {
    val Yellow = Color(0xFFFFD400)
    val Black = Color(0xFF000000)
    val White = Color(0xFFFFFFFF)
    val ButtonFill = Color(0xFF151515)
}

/** Yüksek kontrast tema: siyah zemin, sarı çerçeve, beyaz yazı. */
@Composable
fun GozTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = GozColors.Yellow,
            onPrimary = GozColors.Black,
            background = GozColors.Black,
            onBackground = GozColors.White,
            surface = GozColors.Black,
            onSurface = GozColors.White,
        ),
        content = content,
    )
}

/** TalkBack açık mı? Kök ekranda bir kez okunur ve tüm düğmelere aktarılır. */
val LocalTalkBackOn = staticCompositionLocalOf { false }

/**
 * TalkBack kapalıyken "iki dokunuşla aç" davranışının durumu:
 * ilk dokunuş düğmenin adını söyler, 3 saniye içinde ikinci dokunuş açar.
 */
class TapToActivate {
    var armedLabel: String? = null
    var armedAt: Long = 0L

    fun reset() {
        armedLabel = null
    }
}

val LocalTapState = staticCompositionLocalOf { TapToActivate() }

/**
 * Büyük, yüksek kontrastlı düğme.
 *
 * TalkBack açıkken: TalkBack adını okur, kullanıcı iki kez dokununca [onActivate] çalışır.
 * TalkBack kapalıyken:
 *   confirm = true  → ilk dokunuş adını söyler, ikinci dokunuş açar (yanlışlıkla açmayı önler)
 *   confirm = false → tek dokunuş hemen çalışır (saat, pil, dur gibi zararsız işler)
 */
@Composable
fun BigButton(
    label: String,
    modifier: Modifier = Modifier,
    confirm: Boolean = true,
    hint: String = "Açmak için tekrar dokunun.",
    fontSizeSp: Int = 28,
    onActivate: () -> Unit,
) {
    val talkBack = LocalTalkBackOn.current
    val tap = LocalTapState.current
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .padding(6.dp)
            .border(3.dp, GozColors.Yellow, shape)
            .background(GozColors.ButtonFill, shape)
            .clickable(role = Role.Button) {
                if (talkBack || !confirm) {
                    tap.reset()
                    Haptics.tick()
                    onActivate()
                } else {
                    val now = SystemClock.elapsedRealtime()
                    if (tap.armedLabel == label && now - tap.armedAt < 3000) {
                        tap.reset()
                        Haptics.tick()
                        onActivate()
                    } else {
                        tap.armedLabel = label
                        tap.armedAt = now
                        Haptics.tick()
                        Speaker.speak("$label. $hint")
                    }
                }
            }
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = GozColors.White,
            fontSize = fontSizeSp.sp,
            lineHeight = (fontSizeSp + 6).sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

data class GridItem(
    val label: String,
    val confirm: Boolean = true,
    val hint: String = "Açmak için tekrar dokunun.",
    val action: () -> Unit,
)

/** Düğmeleri ekranı dolduracak şekilde satır satır dizer (varsayılan 2 sütun). */
@Composable
fun ButtonGrid(items: List<GridItem>, modifier: Modifier = Modifier, columns: Int = 2) {
    Column(modifier = modifier.fillMaxSize()) {
        items.chunked(columns).forEach { rowItems ->
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                rowItems.forEach { item ->
                    BigButton(
                        label = item.label,
                        confirm = item.confirm,
                        hint = item.hint,
                        modifier = Modifier.weight(1f).fillMaxSize(),
                        onActivate = item.action,
                    )
                }
                // Son satır eksikse boşluk bırak ki düğmeler aynı genişlikte kalsın.
                repeat(columns - rowItems.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun ScreenTitle(text: String) {
    Text(
        text = text,
        color = GozColors.Yellow,
        fontSize = 30.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics { heading() },
    )
}

@Composable
fun InfoText(text: String) {
    Text(
        text = text,
        color = GozColors.White,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        modifier = Modifier.fillMaxWidth().padding(12.dp),
    )
}

/** Ekran düzeni: başlık + içerik. */
@Composable
fun ScreenColumn(title: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Top) {
        ScreenTitle(title)
        content()
    }
}

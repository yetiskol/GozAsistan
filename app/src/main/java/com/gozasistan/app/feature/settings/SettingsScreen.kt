package com.gozasistan.app.feature.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.gozasistan.app.core.Prefs
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.ui.ButtonGrid
import com.gozasistan.app.ui.GridItem
import com.gozasistan.app.ui.ScreenColumn
import kotlin.math.roundToInt

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    var rate by remember { mutableStateOf(Prefs.speechRate) }
    var readMessages by remember { mutableStateOf(Prefs.readMessages) }
    var askFirst by remember { mutableStateOf(Prefs.askBeforeReading) }
    var announceCalls by remember { mutableStateOf(Prefs.announceCalls) }

    fun changeRate(delta: Float) {
        val newRate = ((rate + delta) * 10).roundToInt() / 10f
        rate = newRate.coerceIn(0.5f, 2.0f)
        Prefs.speechRate = rate
        Speaker.applyRate()
        Speaker.speak("Konuşma hızı yüzde ${(rate * 100).roundToInt()}.")
    }

    fun onOff(v: Boolean) = if (v) "açık" else "kapalı"

    ScreenColumn(title = "Ayarlar") {
        ButtonGrid(
            items = listOf(
                GridItem("Daha yavaş konuş", confirm = false) { changeRate(-0.1f) },
                GridItem("Daha hızlı konuş", confirm = false) { changeRate(0.1f) },
                GridItem("Mesajları oku: ${onOff(readMessages)}", confirm = false) {
                    readMessages = !readMessages
                    Prefs.readMessages = readMessages
                    Speaker.speak("Gelen mesajları sesli okuma ${onOff(readMessages)}.")
                },
                GridItem("Okumadan önce sor: ${onOff(askFirst)}", confirm = false) {
                    askFirst = !askFirst
                    Prefs.askBeforeReading = askFirst
                    Speaker.speak(
                        if (askFirst) "Mesajı okumadan önce soracağım."
                        else "Mesajları sormadan hemen okuyacağım.",
                    )
                },
                GridItem("Arayanı söyle: ${onOff(announceCalls)}", confirm = false) {
                    announceCalls = !announceCalls
                    Prefs.announceCalls = announceCalls
                    Speaker.speak(
                        if (announceCalls) "Telefon çalınca arayanın adını söyleyeceğim."
                        else "Arayanın adını söylemeyeceğim.",
                    )
                },
                GridItem("Türkçe ses paketi") {
                    if (Speaker.turkishAvailable) {
                        Speaker.speak("Türkçe ses yüklü. Ses ayarlarını açıyorum.")
                    }
                    try {
                        context.startActivity(
                            Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } catch (e: ActivityNotFoundException) {
                        Speaker.speak("Ses paketi ekranı açılamadı.")
                    }
                },
                GridItem("Sesi dene", confirm = false) {
                    Speaker.speak("Merhaba, ben Göz Asistan. Sesimi böyle duyuyorsunuz.")
                },
            ),
        )
    }
}

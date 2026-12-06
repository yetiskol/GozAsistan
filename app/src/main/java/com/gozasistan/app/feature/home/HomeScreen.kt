package com.gozasistan.app.feature.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.gozasistan.app.Screen
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.core.TurkishText
import com.gozasistan.app.feature.voice.rememberVoiceCommand
import com.gozasistan.app.ui.BigButton
import com.gozasistan.app.ui.ButtonGrid
import com.gozasistan.app.ui.GridItem
import com.gozasistan.app.ui.ScreenColumn

@Composable
fun HomeScreen(onOpen: (Screen) -> Unit) {
    val context = LocalContext.current
    val voice = rememberVoiceCommand(onOpen)
    ScreenColumn(title = "Göz Asistan") {
        Column(modifier = Modifier.fillMaxSize()) {
            // En sık kullanılacak düğme: ekranın en üstünde, tam genişlikte.
            BigButton(
                label = "Sesli komut",
                confirm = false,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) { voice(false) }
            ButtonGrid(
                modifier = Modifier.weight(3f),
                items = listOf(
                    GridItem("Yazıyı oku") { onOpen(Screen.Reader) },
                    GridItem("Son kullanma tarihi") { onOpen(Screen.Expiry) },
                    GridItem("Mesajlar") { onOpen(Screen.Messages) },
                    GridItem("Ara") { onOpen(Screen.Calls) },
                    GridItem("Saat ve tarih", confirm = false) { Speaker.speak(TurkishText.timeAndDate()) },
                    GridItem("Pil durumu", confirm = false) { Speaker.speak(TurkishText.battery(context)) },
                    GridItem("Ayarlar") { onOpen(Screen.Settings) },
                ),
            )
        }
    }
}

package com.gozasistan.app.feature.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.gozasistan.app.Screen
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.core.TurkishText
import com.gozasistan.app.ui.ButtonGrid
import com.gozasistan.app.ui.GridItem
import com.gozasistan.app.ui.ScreenColumn

@Composable
fun HomeScreen(onOpen: (Screen) -> Unit) {
    val context = LocalContext.current
    ScreenColumn(title = "Göz Asistan") {
        ButtonGrid(
            items = listOf(
                GridItem("Yazıyı oku") { onOpen(Screen.Reader) },
                GridItem("Mesajlar") { onOpen(Screen.Messages) },
                GridItem("Ara") { onOpen(Screen.Calls) },
                GridItem("Saat ve tarih", confirm = false) { Speaker.speak(TurkishText.timeAndDate()) },
                GridItem("Pil durumu", confirm = false) { Speaker.speak(TurkishText.battery(context)) },
                GridItem("Ayarlar") { onOpen(Screen.Settings) },
            ),
        )
    }
}

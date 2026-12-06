package com.gozasistan.app.feature.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.gozasistan.app.core.DeviceSettings
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Prefs
import com.gozasistan.app.core.Shortcuts
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.feature.calls.ContactLookup
import com.gozasistan.app.ui.BigButton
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
    var callerIdGranted by remember { mutableStateOf(ContactLookup.callerIdGranted(context)) }

    // Kullanıcı ayar ekranlarından dönünce durumu yenile.
    LifecycleResumeEffect(Unit) {
        callerIdGranted = ContactLookup.callerIdGranted(context)
        onPauseOrDispose { }
    }

    // Kayıtlı kişilerin adını söyleyebilmek için rehber izni de gerekir.
    val contactsPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            Speaker.speak("Rehber izni verilmedi. Yalnızca numaralar okunacak.")
        }
    }

    val callerIdLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        callerIdGranted = ContactLookup.callerIdGranted(context)
        if (callerIdGranted) {
            Haptics.success()
            Speaker.speak("Arayan kimliği izni verildi. Telefon çalınca arayanın adını söyleyeceğim.")
            val hasContacts = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
            if (!hasContacts) contactsPermission.launch(Manifest.permission.READ_CONTACTS)
        } else {
            Haptics.error()
            Speaker.speak("Arayan kimliği izni verilmedi.")
        }
    }

    fun changeRate(delta: Float) {
        val newRate = ((rate + delta) * 10).roundToInt() / 10f
        rate = newRate.coerceIn(0.5f, 2.0f)
        Prefs.speechRate = rate
        Speaker.applyRate()
        Speaker.speak("Konuşma hızı yüzde ${(rate * 100).roundToInt()}.")
    }

    fun onOff(v: Boolean) = if (v) "açık" else "kapalı"

    val settingItems = listOf(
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
                GridItem(if (callerIdGranted) "Arayan kimliği: izin verildi" else "Arayan kimliği izni ver") {
                    if (callerIdGranted) {
                        Speaker.speak("Arayan kimliği izni zaten verildi.")
                    } else {
                        val intent = ContactLookup.callerIdRequestIntent(context)
                        if (intent == null || !ContactLookup.callerIdAvailable(context)) {
                            Speaker.speak("Bu telefonda arayan kimliği izni verilemiyor. Arayanı bildirimden okumaya çalışacağım.")
                        } else {
                            Speaker.speak("Açılan pencerede Göz Asistan'ı seçin ve onaylayın. Aramalarınız engellenmez, yalnızca arayanın adını söylerim.")
                            try {
                                callerIdLauncher.launch(intent)
                            } catch (e: ActivityNotFoundException) {
                                Speaker.speak("İzin ekranı açılamadı.")
                            }
                        }
                    }
                },
                GridItem("Arka planda çalışma izni") {
                    val msg = if (DeviceSettings.isXiaomi) {
                        "Açılan listede Göz Asistan'ı bulun ve Otomatik başlatma iznini açın. " +
                            "Ayrıca telefonun Ayarlar, Uygulamalar, Göz Asistan bölümünde Pil tasarrufu için Kısıtlama yok seçin, " +
                            "Diğer izinler içinde de Kilit ekranında göster iznini açın."
                    } else {
                        "Uygulama bilgisi açılıyor. Pil bölümünden Göz Asistan için kısıtlamayı kaldırın."
                    }
                    Speaker.speak(msg)
                    if (!DeviceSettings.openBackgroundSettings(context)) {
                        Speaker.speak("Ayar ekranı açılamadı.")
                    }
                },
                GridItem("Bildirim paneline sesli komut ekle") {
                    val asked = Shortcuts.requestQuickSettingsTile(context) { added ->
                        if (added) {
                            Haptics.success()
                            Speaker.speak(
                                "Sesli komut düğmesi eklendi. Ekranın üstünden aşağı iki kez kaydırınca hızlı ayarlarda bulabilirsiniz.",
                            )
                        } else {
                            Speaker.speak("Düğme eklenmedi.")
                        }
                    }
                    if (asked) {
                        Speaker.speak("Açılan pencerede Ekle seçeneğine dokunun.")
                    } else {
                        Speaker.speak(
                            "Bu telefonda düğme otomatik eklenemiyor. Hızlı ayarlarda düzenle bölümünden " +
                                "Sesli komut düğmesini elle ekleyebilirsiniz; bunun için bir kez gören birinden yardım isteyin.",
                        )
                    }
                },
                GridItem("Ana ekrana sesli komut kısayolu ekle") {
                    if (Shortcuts.requestPinnedShortcut(context)) {
                        Speaker.speak(
                            "Açılan pencerede Ekle seçeneğine dokunun. Pencere çıkmazsa telefonun ayarlarından " +
                                "Göz Asistan için Ana ekran kısayolları iznini açın.",
                        )
                    } else {
                        Speaker.speak(
                            "Bu telefonda kısayol eklenemiyor. Göz Asistan simgesine uzun basarak da Sesli komutu açabilirsiniz.",
                        )
                    }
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
            )

    // Ayar çok olduğu için kaydırılabilir liste: her düğme tam genişlikte.
    ScreenColumn(title = "Ayarlar") {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(settingItems) { item ->
                BigButton(
                    label = item.label,
                    confirm = item.confirm,
                    hint = item.hint,
                    fontSizeSp = 24,
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                    onActivate = item.action,
                )
            }
        }
    }
}

package com.gozasistan.app.feature.messages

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.ui.BigButton
import com.gozasistan.app.ui.InfoText
import com.gozasistan.app.ui.LocalTalkBackOn
import com.gozasistan.app.ui.ScreenColumn
import java.text.SimpleDateFormat
import java.util.Date

private fun isListenerEnabled(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

private fun neededPermissions(context: Context): Array<String> {
    val list = mutableListOf(Manifest.permission.RECORD_AUDIO)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        list.add(Manifest.permission.POST_NOTIFICATIONS)
    }
    return list.filter {
        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
    }.toTypedArray()
}

@Composable
fun MessagesScreen() {
    val context = LocalContext.current
    val talkBack = LocalTalkBackOn.current
    val messages by MessageStore.messages.collectAsStateWithLifecycle()

    var listenerEnabled by remember { mutableStateOf(isListenerEnabled(context)) }
    var missingPermissions by remember { mutableStateOf(neededPermissions(context)) }

    // Kullanıcı ayarlardan dönünce durumu yenile.
    LifecycleResumeEffect(Unit) {
        listenerEnabled = isListenerEnabled(context)
        missingPermissions = neededPermissions(context)
        onPauseOrDispose { }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        missingPermissions = neededPermissions(context)
        if (result.values.all { it }) {
            Speaker.speak("İzinler verildi.")
        } else {
            Haptics.error()
            Speaker.speak("Bazı izinler verilmedi. Sesli cevap veya bildirim çalışmayabilir.")
        }
    }

    LaunchedEffect(Unit) {
        if (talkBack) return@LaunchedEffect
        val summary = when {
            !listenerEnabled ->
                "Mesajları okuyabilmem için bildirim erişimi gerekiyor. Üstteki Bildirim erişimini aç düğmesine dokunun."
            messages.isEmpty() -> "Henüz mesaj yok."
            else -> "${messages.size} mesaj var. En yenisi en üstte. Dinlemek için mesaja dokunun."
        }
        Speaker.speak(summary, flush = false)
    }

    ScreenColumn(title = "Mesajlar") {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!listenerEnabled) {
                BigButton(
                    label = "Bildirim erişimini aç",
                    modifier = Modifier.fillMaxWidth().height(130.dp),
                ) {
                    Speaker.speak(
                        "Açılan listede Göz Asistan'ı bulun ve izni açın. Sonra geri dönün.",
                    )
                    try {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    } catch (e: ActivityNotFoundException) {
                        Speaker.speak("Ayar ekranı açılamadı.")
                    }
                }
            }
            if (missingPermissions.isNotEmpty()) {
                BigButton(
                    label = "Mikrofon ve bildirim izni ver",
                    modifier = Modifier.fillMaxWidth().height(130.dp),
                ) {
                    Speaker.speak("Mesajı okumadan önce evet ya da hayır cevabınızı duymak için mikrofon izni istiyorum.")
                    permissionLauncher.launch(missingPermissions)
                }
            }
            if (messages.isEmpty()) {
                InfoText("Henüz mesaj yok. Yeni mesajlar geldikçe burada listelenir.")
            } else {
                val timeFormat = remember { SimpleDateFormat("HH:mm", Speaker.turkish) }
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(messages, key = { it.id }) { m ->
                        val time = timeFormat.format(Date(m.time))
                        BigButton(
                            label = "${m.sender}, ${m.appName}, saat $time",
                            confirm = false,
                            fontSizeSp = 24,
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                        ) {
                            MessageAnnouncer.readNow(m, withIntro = true)
                        }
                    }
                }
            }
        }
    }
}

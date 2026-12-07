package com.gozasistan.app.feature.setup

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gozasistan.app.core.DeviceSettings
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Prefs
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.core.VoiceAnswer
import com.gozasistan.app.feature.calls.ContactLookup
import com.gozasistan.app.ui.BigButton
import com.gozasistan.app.ui.InfoText
import com.gozasistan.app.ui.ScreenColumn

/** Bir adımda yapılacak iş. */
private sealed interface StepAction {
    /** Android'in izin penceresi. */
    class Runtime(val permissions: List<String>) : StepAction

    /** Bir ayar ekranı açılır; kullanıcı dönünce kontrol edilir. */
    class Open(val intents: (Context) -> List<Intent>) : StepAction

    /** Android'in rol seçme penceresi (ör. arayan kimliği). */
    class Role(val intent: (Context) -> Intent?) : StepAction
}

private class SetupStep(
    val title: String,
    /** Bu izin neden gerekli, tek cümle. */
    val why: String,
    /** Açılan pencerede/ekranda nereye dokunulacak. */
    val tapHint: String,
    /** Verildi mi? Kontrol edilemiyorsa null (ör. Xiaomi otomatik başlatma). */
    val isDone: ((Context) -> Boolean)?,
    val action: StepAction,
)

private fun granted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private const val ALLOW_HINT = "Açılan pencerede İzin ver ya da Uygulamayı kullanırken seçeneğine dokunun."

/** Telefona ve Android sürümüne uygun adımlar, sırayla. */
private fun buildSteps(context: Context): List<SetupStep> {
    val steps = mutableListOf<SetupStep>()
    steps += SetupStep(
        "Türkçe ses",
        "Size Türkçe konuşabilmem için telefonda Türkçe ses paketi olmalı.",
        "Açılan ekranda Türkçe dilini bulup indirin, sonra geri dönün.",
        isDone = { Speaker.turkishAvailable },
        action = StepAction.Open { listOf(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) },
    )
    steps += SetupStep(
        "Mikrofon izni",
        "Sesli komutlarınızı ve evet, hayır cevaplarınızı duyabilmem için gerekli.",
        ALLOW_HINT,
        isDone = { granted(it, Manifest.permission.RECORD_AUDIO) },
        action = StepAction.Runtime(listOf(Manifest.permission.RECORD_AUDIO)),
    )
    steps += SetupStep(
        "Kamera izni",
        "Yazıları ve son kullanma tarihlerini okuyabilmem için gerekli.",
        ALLOW_HINT,
        isDone = { granted(it, Manifest.permission.CAMERA) },
        action = StepAction.Runtime(listOf(Manifest.permission.CAMERA)),
    )
    steps += SetupStep(
        "Rehber izni",
        "Ahmet'i ara dediğinizde kişiyi bulmak ve arayanın adını söylemek için gerekli.",
        ALLOW_HINT,
        isDone = { granted(it, Manifest.permission.READ_CONTACTS) },
        action = StepAction.Runtime(listOf(Manifest.permission.READ_CONTACTS)),
    )
    steps += SetupStep(
        "Arama izni",
        "Sizin yerinize telefon araması başlatabilmem için gerekli.",
        ALLOW_HINT,
        isDone = { granted(it, Manifest.permission.CALL_PHONE) },
        action = StepAction.Runtime(listOf(Manifest.permission.CALL_PHONE)),
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        steps += SetupStep(
            "Bildirim izni",
            "Uygulama arka plandayken gelen mesajı size haber verebilmem için gerekli.",
            ALLOW_HINT,
            isDone = { granted(it, Manifest.permission.POST_NOTIFICATIONS) },
            action = StepAction.Runtime(listOf(Manifest.permission.POST_NOTIFICATIONS)),
        )
    }
    steps += SetupStep(
        "Bildirim erişimi",
        "WhatsApp ve SMS mesajlarını okuyabilmem ve arayanı söyleyebilmem için gelen bildirimleri görmem gerekiyor.",
        "Açılan ekranda Göz Asistan anahtarına dokunup açın. Bir uyarı çıkarsa İzin ver deyin. Sonra geri dönün.",
        isDone = { NotificationManagerCompat.getEnabledListenerPackages(it).contains(it.packageName) },
        action = StepAction.Open { DeviceSettings.notificationAccessIntents(it) },
    )
    if (ContactLookup.callerIdAvailable(context)) {
        steps += SetupStep(
            "Arayan kimliği",
            "Telefon çalınca arayanın adını söyleyebilmem için gerekli. Aramalarınız engellenmez.",
            "Açılan pencerede Göz Asistan'ı seçip onaylayın.",
            isDone = { ContactLookup.callerIdGranted(it) },
            action = StepAction.Role { ContactLookup.callerIdRequestIntent(it) },
        )
    }
    steps += SetupStep(
        "Pil kısıtlaması",
        "Telefon pil tasarrufu için beni kapatmasın, mesajları ve aramaları kaçırmayayım diye gerekli.",
        "Açılan pencerede İzin ver ya da Kısıtlama yok seçeneğine dokunun, sonra geri dönün.",
        isDone = { DeviceSettings.isIgnoringBattery(it) },
        action = StepAction.Open { DeviceSettings.batteryIntents(it) },
    )
    if (DeviceSettings.isXiaomi) {
        steps += SetupStep(
            "Otomatik başlatma",
            "Xiaomi telefonlar uygulamaları arka planda kapatır. Telefon açılınca da çalışabilmem için gerekli.",
            "Açılan listede Göz Asistan'ın yanındaki anahtarı açın, sonra geri dönün.",
            isDone = null,
            action = StepAction.Open { DeviceSettings.autostartIntents(it) },
        )
        steps += SetupStep(
            "Kilit ekranında gösterme",
            "Güç tuşuyla açılan sesli komut, ekran kilitliyken de görünebilsin diye gerekli.",
            "Açılan listede Kilit ekranında göster seçeneğine dokunup Her zaman izin ver seçin, sonra geri dönün.",
            isDone = null,
            action = StepAction.Open { DeviceSettings.xiaomiOtherPermissionIntents(it) },
        )
    }
    steps += SetupStep(
        "Güç tuşu asistanı",
        "Güç tuşuna basılı tutunca sizi dinleyebilmem için Göz Asistan'ı dijital asistan yapmam gerekiyor. " +
            "Bunu yaparsanız güç tuşu Google Asistan yerine Göz Asistan'ı açar.",
        "Açılan ekranda Dijital asistan uygulaması bölümüne girip Göz Asistan'ı seçin, sonra geri dönün.",
        isDone = { DeviceSettings.isDefaultAssistant(it) },
        action = StepAction.Open { DeviceSettings.assistantIntents() },
    )
    return steps
}

/**
 * Kurulum yardımcısı: her izin için önce "Ayarlamamı ister misiniz?" diye sorar.
 * Cevap sesle (evet / hayır) ya da ekrandaki iki büyük düğmeyle verilir.
 * "Evet" denince ilgili pencere/ekran açılır, nereye dokunulacağı söylenir; dönünce sonuç kontrol edilir.
 * Zaten verilmiş izinler sorulmadan geçilir.
 */
@Composable
fun SetupScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val steps = remember { buildSteps(context) }
    var index by remember { mutableStateOf(0) }
    // Bir ayar ekranı açıldı, kullanıcının geri dönmesi bekleniyor.
    val waitingReturn = remember { booleanArrayOf(false) }

    fun currentStep(): SetupStep? = steps.getOrNull(index)

    fun next() {
        VoiceAnswer.cancel()
        waitingReturn[0] = false
        index++
    }

    fun report(step: SetupStep) {
        when (step.isDone?.invoke(context)) {
            true -> {
                Haptics.success()
                Speaker.speak("${step.title} tamam.", flush = false)
            }
            false -> {
                Haptics.error()
                Speaker.speak(
                    "${step.title} açılmadı. İsterseniz sonra Ayarlar'daki Kurulum yardımcısından tekrar deneyebilirsiniz.",
                    flush = false,
                )
            }
            null -> Speaker.speak("Devam ediyorum.", flush = false)
        }
    }

    val runtimeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        currentStep()?.let { report(it) }
        next()
    }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        currentStep()?.let { report(it) }
        next()
    }

    fun perform(step: SetupStep) {
        VoiceAnswer.cancel()
        when (val action = step.action) {
            is StepAction.Runtime -> {
                Speaker.speak(step.tapHint)
                runtimeLauncher.launch(action.permissions.toTypedArray())
            }
            is StepAction.Role -> {
                val intent = action.intent(context)
                if (intent == null) {
                    Speaker.speak("Bu telefonda bu ayar yapılamıyor. Geçiyorum.")
                    next()
                } else {
                    Speaker.speak(step.tapHint)
                    try {
                        roleLauncher.launch(intent)
                    } catch (e: Exception) {
                        Speaker.speak("Ayar penceresi açılamadı. Geçiyorum.", flush = false)
                        next()
                    }
                }
            }
            is StepAction.Open -> {
                Speaker.speak(step.tapHint)
                if (DeviceSettings.openFirst(context, action.intents(context))) {
                    waitingReturn[0] = true
                } else {
                    Speaker.speak("Bu ayar ekranı açılamadı. Geçiyorum.", flush = false)
                    next()
                }
            }
        }
    }

    // Ayar ekranından dönünce: sonucu söyle, sonraki adıma geç.
    val onReturned = rememberUpdatedState {
        currentStep()?.let { report(it) }
        next()
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && waitingReturn[0]) {
                waitingReturn[0] = false
                onReturned.value()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        // Yardımcı kendiliğinden yalnız ilk açılışta başlar; sonra Ayarlar'dan açılır.
        Prefs.setupDone = true
        Speaker.speak(
            "Kurulum yardımcısı. Telefonun ayarlarını ve izinlerini birlikte yapacağız. " +
                "Her adımda önce size soracağım. Zaten açık olanları atlayacağım.",
        )
    }

    // Her adımda: zaten açıksa geç, değilse sor.
    LaunchedEffect(index) {
        val step = currentStep()
        if (step == null) {
            VoiceAnswer.cancel()
            Speaker.speak("Kurulum bitti. Ana ekrana dönüyorum.", flush = false)
            onFinish()
            return@LaunchedEffect
        }
        if (step.isDone?.invoke(context) == true) {
            index++
            return@LaunchedEffect
        }
        val canListen = VoiceAnswer.canListen(context)
        val howToAnswer = if (canListen) {
            "Evet ya da hayır deyin, veya ekrandaki düğmelere dokunun."
        } else {
            "Ekranın üst yarısındaki Evet düğmesine ya da alt yarısındaki Hayır düğmesine dokunun."
        }
        val stepAtAsk = index
        Speaker.speak("${step.title}. ${step.why} Ayarlamamı ister misiniz? $howToAnswer", flush = false) {
            if (!canListen || index != stepAtAsk) return@speak
            VoiceAnswer.listenYesNo(context) { answer ->
                if (index != stepAtAsk) return@listenYesNo
                when (answer) {
                    true -> perform(step)
                    false -> {
                        Speaker.speak("Geçiyorum.")
                        next()
                    }
                    null -> Speaker.speak("Anlayamadım. Üstteki Evet ya da alttaki Hayır düğmesine dokunun.")
                }
            }
        }
    }

    val step = currentStep()
    ScreenColumn(title = "Kurulum") {
        Column(modifier = Modifier.fillMaxSize()) {
            InfoText(
                if (step != null) "Adım ${index + 1} / ${steps.size}: ${step.title}" else "Kurulum bitti.",
            )
            BigButton(
                label = "Evet, ayarla",
                confirm = false,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                currentStep()?.let { perform(it) }
            }
            BigButton(
                label = "Hayır, geç",
                confirm = false,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                Speaker.speak("Geçiyorum.")
                next()
            }
            BigButton(
                label = "Kurulumu bitir",
                modifier = Modifier.fillMaxWidth().height(100.dp),
            ) {
                VoiceAnswer.cancel()
                Speaker.speak("Kurulum bitti. Ana ekrana dönüyorum.")
                onFinish()
            }
        }
    }
}

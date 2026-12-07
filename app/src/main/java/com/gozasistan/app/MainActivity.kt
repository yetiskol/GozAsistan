package com.gozasistan.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.gozasistan.app.core.AppState
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.core.VoiceAnswer
import com.gozasistan.app.core.rememberTalkBackOn
import com.gozasistan.app.feature.calls.CallsScreen
import com.gozasistan.app.feature.home.HomeScreen
import com.gozasistan.app.feature.messages.MessageAnnouncer
import com.gozasistan.app.feature.messages.MessageStore
import com.gozasistan.app.feature.messages.MessagesScreen
import com.gozasistan.app.feature.reader.TextReaderScreen
import com.gozasistan.app.feature.settings.SettingsScreen
import com.gozasistan.app.feature.setup.SetupScreen
import com.gozasistan.app.core.Prefs
import com.gozasistan.app.ui.GozColors
import com.gozasistan.app.ui.GozTheme
import com.gozasistan.app.ui.LocalTalkBackOn
import com.gozasistan.app.ui.LocalTapState
import com.gozasistan.app.ui.TapToActivate

enum class Screen(val spokenName: String) {
    Home("Ana ekran."),
    Reader("Yazı okuma. Telefonu yazıya doğru, yaklaşık bir karış uzakta tutun. Yazıyı görünce okurum."),
    Expiry("Son kullanma tarihi. Ürünü kameraya bir karış uzakta tutun ve yavaşça çevirin. Tarihi bulunca söylerim."),
    Messages("Mesajlar."),
    Calls("Arama. Favori kişileriniz burada."),
    Settings("Ayarlar."),
    Setup(""),
}

private const val HOME_INTRO =
    "Göz Asistan açıldı. En üstte, ekran boyunca Sesli komut düğmesi var. " +
        "Dokunup Ahmet'i ara, saat kaç ya da mesajları oku diyebilirsiniz. " +
        "Altında yedi düğme var: Yazıyı oku ve Son kullanma tarihi, Mesajlar ve Ara, Saat ve Pil, en altta Ayarlar. " +
        "Bir düğmeye dokununca adını söylerim, açmak için tekrar dokunun. " +
        "Geri dönmek için telefonun geri hareketini kullanın."

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_MESSAGE_ID = "message_id"
        /** Sesli komut kısayolundan belirli bir ekranı açmak için (Screen adı). */
        const val EXTRA_OPEN_SCREEN = "open_screen"
    }

    /** Dışarıdan istenen ekran; AppRoot görünce açar ve sıfırlar. */
    private val requestedScreen = mutableStateOf<Screen?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent {
            GozTheme {
                AppRoot(requestedScreen)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        AppState.inForeground = true
    }

    override fun onStop() {
        super.onStop()
        AppState.inForeground = false
        VoiceAnswer.cancel()
    }

    /** "Okumak için dokunun" bildirimine dokunulduysa o mesajı oku. */
    private fun handleIntent(intent: Intent?) {
        intent?.getStringExtra(EXTRA_OPEN_SCREEN)?.let { name ->
            intent.removeExtra(EXTRA_OPEN_SCREEN)
            requestedScreen.value = Screen.entries.firstOrNull { it.name == name }
        }
        val id = intent?.getLongExtra(EXTRA_MESSAGE_ID, -1L) ?: -1L
        if (id < 0) return
        intent?.removeExtra(EXTRA_MESSAGE_ID)
        val message = MessageStore.find(id)
        if (message != null) {
            MessageAnnouncer.readNow(message, withIntro = true)
        } else {
            Speaker.speak("Bu mesaj artık bulunamadı. Mesajlar bölümüne bakabilirsiniz.")
        }
    }
}

@Composable
private fun AppRoot(requestedScreen: MutableState<Screen?>) {
    val talkBack by rememberTalkBackOn()
    // İlk açılışta kurulum yardımcısı kendiliğinden başlar.
    var screen by rememberSaveable { mutableStateOf(if (Prefs.setupDone) Screen.Home else Screen.Setup) }
    var introDone by rememberSaveable { mutableStateOf(!Prefs.setupDone) }
    val tapState = remember { TapToActivate() }

    // Sesli komut kısayolu "yazı oku" gibi bir ekran istediyse onu aç.
    val requested = requestedScreen.value
    LaunchedEffect(requested) {
        if (requested != null) {
            introDone = true
            screen = requested
            requestedScreen.value = null
        }
    }

    // Ekran değişince adını söyle (TalkBack kapalıysa; açıksa TalkBack başlığı okur).
    LaunchedEffect(screen) {
        tapState.reset()
        if (talkBack || screen == Screen.Setup) return@LaunchedEffect
        if (screen == Screen.Home && !introDone) {
            introDone = true
            Speaker.speak(HOME_INTRO)
        } else {
            Speaker.speak(screen.spokenName)
        }
    }

    BackHandler(enabled = screen != Screen.Home) {
        screen = Screen.Home
    }

    CompositionLocalProvider(
        LocalTalkBackOn provides talkBack,
        LocalTapState provides tapState,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GozColors.Black)
                .systemBarsPadding(),
        ) {
            when (screen) {
                Screen.Home -> HomeScreen(onOpen = { screen = it })
                Screen.Reader -> TextReaderScreen()
                Screen.Expiry -> TextReaderScreen(startInExpiry = true)
                Screen.Messages -> MessagesScreen()
                Screen.Calls -> CallsScreen()
                Screen.Settings -> SettingsScreen(onOpenSetup = { screen = Screen.Setup })
                Screen.Setup -> SetupScreen(onFinish = { screen = Screen.Home })
            }
        }
    }
}

package com.gozasistan.app

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.gozasistan.app.core.VoiceAnswer
import com.gozasistan.app.core.rememberTalkBackOn
import com.gozasistan.app.feature.voice.rememberVoiceCommand
import com.gozasistan.app.ui.BigButton
import com.gozasistan.app.ui.GozColors
import com.gozasistan.app.ui.GozTheme
import com.gozasistan.app.ui.LocalTalkBackOn
import com.gozasistan.app.ui.LocalTapState
import com.gozasistan.app.ui.ScreenColumn
import com.gozasistan.app.ui.TapToActivate

/**
 * Uygulama kapalıyken sesli komut: bildirim panelindeki "Sesli komut" düğmesi ve
 * ana ekran kısayolu bu ekranı açar. Açılır açılmaz dinlemeye başlar.
 * Kilit ekranının üstünde de açılır. Mikrofon yalnız bu ekran açıkken dinler.
 */
class VoiceCommandActivity : ComponentActivity() {

    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        setContent {
            GozTheme {
                VoiceRoot(
                    onOpen = { openInApp(it) },
                    onClose = { finish() },
                )
            }
        }
        // Unutulursa kendiliğinden kapansın.
        main.postDelayed({ finish() }, 60_000)
    }

    /** "Yazı oku" gibi uygulama ekranı gerektiren komutlarda ana uygulamayı o ekranla aç. */
    private fun openInApp(screen: Screen) {
        val intent = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_SCREEN, screen.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        startActivity(intent)
        finish()
    }

    override fun onStop() {
        super.onStop()
        // Arama ekranı açıldıysa veya kullanıcı çıktıysa bu ekranı kapat.
        VoiceAnswer.cancel()
        finish()
    }

    override fun onDestroy() {
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}

@Composable
private fun VoiceRoot(onOpen: (Screen) -> Unit, onClose: () -> Unit) {
    val talkBack by rememberTalkBackOn()
    val tapState = remember { TapToActivate() }
    val voice = rememberVoiceCommand(onOpen)

    LaunchedEffect(Unit) { voice(false) }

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
            ScreenColumn(title = "Sesli komut") {
                Column(modifier = Modifier.fillMaxSize()) {
                    BigButton(
                        label = "Tekrar dinle",
                        confirm = false,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    ) { voice(false) }
                    BigButton(
                        label = "Kapat",
                        confirm = false,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    ) { onClose() }
                }
            }
        }
    }
}

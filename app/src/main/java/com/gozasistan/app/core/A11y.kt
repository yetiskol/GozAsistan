package com.gozasistan.app.core

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** TalkBack (dokunarak keşfet) açık mı? Açıksa düğme adlarını TalkBack söyler, biz söylemeyiz. */
fun isTalkBackOn(context: Context): Boolean {
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    return am?.isTouchExplorationEnabled == true
}

/** TalkBack açılıp kapandığında ekranı güncelleyen durum. */
@Composable
fun rememberTalkBackOn(): State<Boolean> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(isTalkBackOn(context)) }
    DisposableEffect(context) {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { enabled ->
            state.value = enabled
        }
        am?.addTouchExplorationStateChangeListener(listener)
        onDispose { am?.removeTouchExplorationStateChangeListener(listener) }
    }
    return state
}

/** Uygulama ön planda mı? Ön plandaysa gelen mesajı sesli soruyla sorarız. */
object AppState {
    @Volatile
    var inForeground: Boolean = false
}

package com.gozasistan.app.core

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.gozasistan.app.R
import com.gozasistan.app.VoiceCommandActivity
import com.gozasistan.app.VoiceTileService

/** Sesli komutu uygulama kapalıyken açmak için kısayollar. */
object Shortcuts {

    /**
     * Bildirim paneline "Sesli komut" düğmesi eklemeyi ister (Android 13+ sistem penceresi).
     * Daha eski sürümde false döner; düğme elle eklenmelidir.
     */
    fun requestQuickSettingsTile(context: Context, onResult: (Boolean) -> Unit): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val sbm = context.getSystemService(StatusBarManager::class.java) ?: return false
        return try {
            sbm.requestAddTileService(
                ComponentName(context, VoiceTileService::class.java),
                context.getString(R.string.tile_voice),
                Icon.createWithResource(context, R.drawable.ic_mic),
                context.mainExecutor,
            ) { result ->
                onResult(
                    result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                        result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED,
                )
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Ana ekrana "Sesli komut" simgesi eklemeyi ister. */
    fun requestPinnedShortcut(context: Context): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val intent = Intent(context, VoiceCommandActivity::class.java).setAction(Intent.ACTION_VIEW)
        val info = ShortcutInfoCompat.Builder(context, "voice_pinned")
            .setShortLabel(context.getString(R.string.shortcut_voice_short))
            .setLongLabel(context.getString(R.string.shortcut_voice_long))
            .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_voice))
            .setIntent(intent)
            .build()
        return try {
            ShortcutManagerCompat.requestPinShortcut(context, info, null)
        } catch (e: Exception) {
            false
        }
    }
}

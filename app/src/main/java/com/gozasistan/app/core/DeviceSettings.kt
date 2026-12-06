package com.gozasistan.app.core

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Xiaomi (MIUI / HyperOS) ve benzeri telefonlar arka plandaki uygulamaları kapatır;
 * bu da bildirim dinleyiciyi ve arayan kimliğini durdurabilir.
 * Burada kullanıcıyı doğru ayar ekranına götürüyoruz.
 */
object DeviceSettings {

    val isXiaomi: Boolean
        get() = Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) ||
            Build.BRAND.equals("Redmi", ignoreCase = true) ||
            Build.BRAND.equals("POCO", ignoreCase = true)

    /** Xiaomi "Otomatik başlatma" ekranını açar; olmazsa uygulama bilgisi ekranını açar. */
    fun openBackgroundSettings(context: Context): Boolean {
        val candidates = mutableListOf<Intent>()
        if (isXiaomi) {
            candidates.add(
                Intent().setComponent(
                    ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity",
                    ),
                ),
            )
        }
        candidates.add(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        )
        for (intent in candidates) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (e: Exception) {
                // Sıradakini dene.
            }
        }
        return false
    }
}

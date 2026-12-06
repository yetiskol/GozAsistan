package com.gozasistan.app.core

import android.app.role.RoleManager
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

    /** Göz Asistan varsayılan dijital asistan mı (güç tuşuna basılı tutunca açılan)? */
    fun isDefaultAssistant(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val rm = context.getSystemService(RoleManager::class.java) ?: return false
            return rm.isRoleHeld(RoleManager.ROLE_ASSISTANT)
        }
        val current = Settings.Secure.getString(context.contentResolver, "assistant")
        return current?.startsWith(context.packageName) == true
    }

    /** "Dijital asistan uygulaması" seçim ekranını açar. */
    fun openAssistantSettings(context: Context): Boolean {
        val candidates = listOf(
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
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

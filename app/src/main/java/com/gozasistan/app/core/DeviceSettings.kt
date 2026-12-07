package com.gozasistan.app.core

import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.gozasistan.app.feature.messages.MessageListenerService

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

    /** Sıradaki ekranlardan ilk açılabileni açar. */
    fun openFirst(context: Context, intents: List<Intent>): Boolean {
        for (intent in intents) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (e: Exception) {
                // Sıradakini dene.
            }
        }
        return false
    }

    private fun appDetails(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    /** Pil tasarrufu bu uygulamayı kısıtlamıyor mu? */
    fun isIgnoringBattery(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** "Pil kısıtlaması olmasın" penceresi; olmazsa pil ayarları listesi, olmazsa uygulama bilgisi. */
    @SuppressLint("BatteryLife")
    fun batteryIntents(context: Context): List<Intent> = listOf(
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", context.packageName, null)),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        appDetails(context),
    )

    /** Bildirim erişimi: Android 11+ doğrudan Göz Asistan'ın anahtarını açar, olmazsa listeyi. */
    fun notificationAccessIntents(context: Context): List<Intent> {
        val list = mutableListOf<Intent>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            list.add(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    ComponentName(context, MessageListenerService::class.java).flattenToString(),
                ),
            )
        }
        list.add(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        return list
    }

    /** Xiaomi "Otomatik başlatma" listesi. */
    fun autostartIntents(context: Context): List<Intent> = listOf(
        Intent().setComponent(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        ),
        appDetails(context),
    )

    /** Xiaomi "Diğer izinler" (kilit ekranında göster, arka planda açılır pencere). */
    fun xiaomiOtherPermissionIntents(context: Context): List<Intent> = listOf(
        Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", context.packageName),
        Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", context.packageName),
        appDetails(context),
    )

    /** Dijital asistan seçimi ekranları. */
    fun assistantIntents(): List<Intent> = listOf(
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
    )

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

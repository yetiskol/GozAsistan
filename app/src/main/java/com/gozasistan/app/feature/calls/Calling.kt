package com.gozasistan.app.feature.calls

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Speaker

/** Telefon araması başlatma; favoriler ekranı ve sesli komut ortak kullanır. */
object Calling {

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

    fun place(context: Context, name: String, number: String) {
        if (!hasPermission(context)) {
            Haptics.error()
            Speaker.speak("Arama izni yok. Ara bölümünden bir kişiye dokunarak izin verebilirsiniz.")
            return
        }
        Speaker.speak("$name aranıyor.")
        try {
            val intent = Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Haptics.error()
            Speaker.speak("Bu cihaz telefon araması yapamıyor.")
        } catch (e: SecurityException) {
            Haptics.error()
            Speaker.speak("Arama izni yok.")
        }
    }
}

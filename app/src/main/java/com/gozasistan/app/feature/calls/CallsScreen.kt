package com.gozasistan.app.feature.calls

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.gozasistan.app.core.Favorite
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Prefs
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.ui.BigButton
import com.gozasistan.app.ui.InfoText
import com.gozasistan.app.ui.ScreenColumn

/** Rehberden bir telefon numarası seçtirir. Rehber izni gerekmez: seçilen kayda geçici erişim verilir. */
private class PickPhoneNumber : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        if (resultCode == Activity.RESULT_OK) intent?.data else null
}

private fun readPicked(context: Context, uri: Uri): Favorite? {
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER,
    )
    return try {
        context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return null
            val name = c.getString(0)?.trim().takeUnless { it.isNullOrEmpty() } ?: "İsimsiz kişi"
            val number = c.getString(1)?.trim().takeUnless { it.isNullOrEmpty() } ?: return null
            Favorite(name, number)
        }
    } catch (e: Exception) {
        null
    }
}

private fun placeCall(context: Context, favorite: Favorite) {
    Speaker.speak("${favorite.name} aranıyor.")
    try {
        context.startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", favorite.number, null)))
    } catch (e: ActivityNotFoundException) {
        Haptics.error()
        Speaker.speak("Bu cihaz telefon araması yapamıyor.")
    } catch (e: SecurityException) {
        Haptics.error()
        Speaker.speak("Arama izni yok.")
    }
}

@Composable
fun CallsScreen() {
    val context = LocalContext.current
    var favorites by remember { mutableStateOf(Prefs.favorites) }
    var deleteMode by remember { mutableStateOf(false) }
    var pendingCall by remember { mutableStateOf<Favorite?>(null) }

    val callPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val target = pendingCall
        pendingCall = null
        if (granted && target != null) {
            placeCall(context, target)
        } else if (!granted) {
            Haptics.error()
            Speaker.speak("Arama izni verilmedi.")
        }
    }

    val picker = rememberLauncherForActivityResult(PickPhoneNumber()) { uri ->
        if (uri == null) {
            Speaker.speak("Kişi seçilmedi.")
            return@rememberLauncherForActivityResult
        }
        val picked = readPicked(context, uri)
        if (picked == null) {
            Haptics.error()
            Speaker.speak("Bu kişinin numarası okunamadı.")
        } else if (favorites.any { it.number == picked.number }) {
            Speaker.speak("${picked.name} zaten favorilerde.")
        } else {
            favorites = favorites + picked
            Prefs.favorites = favorites
            Haptics.success()
            Speaker.speak("${picked.name} favorilere eklendi.")
        }
    }

    fun call(f: Favorite) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            placeCall(context, f)
        } else {
            pendingCall = f
            Speaker.speak("Arama yapabilmem için izin gerekiyor.")
            callPermission.launch(Manifest.permission.CALL_PHONE)
        }
    }

    ScreenColumn(title = if (deleteMode) "Favori silme" else "Arama") {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxWidth().height(130.dp)) {
                BigButton(
                    label = "Kişi ekle",
                    modifier = Modifier.weight(1f).fillMaxSize(),
                ) {
                    Speaker.speak("Rehber açılıyor. Bir kişi seçin.")
                    try {
                        picker.launch(Unit)
                    } catch (e: ActivityNotFoundException) {
                        Speaker.speak("Rehber açılamadı.")
                    }
                }
                BigButton(
                    label = if (deleteMode) "Silmeyi bitir" else "Kişi sil",
                    confirm = false,
                    modifier = Modifier.weight(1f).fillMaxSize(),
                ) {
                    deleteMode = !deleteMode
                    Speaker.speak(
                        if (deleteMode) "Silme açık. Silmek istediğiniz kişiye iki kez dokunun."
                        else "Silme kapandı.",
                    )
                }
            }
            if (favorites.isEmpty()) {
                InfoText("Henüz favori kişi yok. Kişi ekle düğmesiyle rehberden ekleyin.")
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(favorites, key = { it.number }) { f ->
                        BigButton(
                            label = if (deleteMode) "Sil: ${f.name}" else f.name,
                            hint = if (deleteMode) "Silmek için tekrar dokunun." else "Aramak için tekrar dokunun.",
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                        ) {
                            if (deleteMode) {
                                favorites = favorites - f
                                Prefs.favorites = favorites
                                Speaker.speak("${f.name} silindi.")
                            } else {
                                call(f)
                            }
                        }
                    }
                }
            }
        }
    }
}

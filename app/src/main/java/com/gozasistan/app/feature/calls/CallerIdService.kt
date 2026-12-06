package com.gozasistan.app.feature.calls

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService

/**
 * Android'in "arayan kimliği" servisi. Kullanıcı Ayarlar'dan izin verince
 * her gelen aramada, telefon çalmadan önce numarayı alır.
 * Aramayı asla engellemez; yalnızca arayanın adını söyletir.
 */
class CallerIdService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        // Aramaya izin ver (5 saniye içinde cevap verilmesi zorunlu).
        respondToCall(callDetails, CallResponse.Builder().build())

        val incoming = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            callDetails.callDirection == Call.Details.DIRECTION_INCOMING
        if (!incoming) return

        val number = callDetails.handle?.schemeSpecificPart
        CallAnnouncer.onIncomingCall(this, number)
    }
}

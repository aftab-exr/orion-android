package com.aaftab.orion

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract.CommonDataKinds.Phone as PhoneRow
import android.telephony.TelephonyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

class AndroidPhone(private val activity: Activity) : Phone {
    override fun contactsAllowed() = granted(Manifest.permission.READ_CONTACTS)
    override fun callsAllowed() = granted(Manifest.permission.CALL_PHONE)
    private fun granted(permission: String) =
        activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    override suspend fun lookup(name: String): List<Destination> = withContext(Dispatchers.IO) {
        val matches = mutableListOf<Destination>()
        // The parser restricts names to letters, combining marks and simple separators.
        activity.contentResolver.query(
            PhoneRow.CONTENT_URI,
            arrayOf(PhoneRow.DISPLAY_NAME, PhoneRow.NUMBER),
            "${PhoneRow.DISPLAY_NAME} LIKE ?",
            arrayOf("%$name%"),
            PhoneRow.DISPLAY_NAME + " ASC"
        )?.use { rows ->
            while (rows.moveToNext()) {
                ensureActive()
                val label = rows.getString(0) ?: continue
                val number = rows.getString(1) ?: continue
                if (matches.size > 30) break
                matches.add(Destination(label, number))
            }
        }
        matches
    }

    override fun nonEmergency(number: String): Boolean = try {
        val telephony = activity.getSystemService(TelephonyManager::class.java)
        @Suppress("DEPRECATION")
        val capable = if (Build.VERSION.SDK_INT >= 35) telephony?.isDeviceVoiceCapable else telephony?.isVoiceCapable
        capable == true && telephony != null && !telephony.isEmergencyNumber(number)
    } catch (_: RuntimeException) {
        false
    }

    override fun openDialer(number: String) = launch(Intent.ACTION_DIAL, number)

    override fun directCall(number: String): Boolean =
        callsAllowed() && nonEmergency(number) && launch(Intent.ACTION_CALL, number)

    private fun launch(action: String, number: String): Boolean = try {
        activity.startActivity(Intent(action, Uri.fromParts("tel", number, null)))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}

package io.github.grzesiekkedzior.tunescape.playback

import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import java.security.MessageDigest

/** Library access is independent of permission to control the current media session. */
@OptIn(markerClass = [UnstableApi::class])
internal class CarControllerTrust(private val packages: PackageManager) {
    fun isVerifiedHost(controller: MediaSession.ControllerInfo): Boolean {
        val pins = releasePins[controller.packageName] ?: return false
        if (!controller.isPackageNameVerified || controller.uid < 0 ||
            packages.getPackagesForUid(controller.uid)?.contains(controller.packageName) != true) return false
        return hasReleaseCertificate(controller.packageName, pins)
    }

    @Suppress("DEPRECATION")
    private fun hasReleaseCertificate(packageName: String, pins: Set<String>): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // A platform-verified signing history supports legitimate certificate rotation.
            pins.any { packages.hasSigningCertificate(packageName, it.hexBytes(), PackageManager.CERT_INPUT_SHA256) }
        } else {
            val signatures = packages.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
            signatures?.singleOrNull()?.let { signature ->
                pins.any { MessageDigest.isEqual(MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()), it.hexBytes()) }
            } == true
        }
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun String.hexBytes() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private companion object {
        // Production and rotated production certificates documented by the official Android UAMP sample.
        // https://github.com/android/uamp/blob/main/common/src/main/res/xml/allowed_media_browser_callers.xml
        val releasePins = mapOf(
            "com.google.android.projection.gearhead" to setOf(
                "fdb00c43dbde8b51cb312aa81d3b5fa17713adb94b28f598d77f8eb89daceedf",
                "1ca8dcc0bed3cbd872d2cb791200c0292ca9975768a82d676b8b424fb65b5295",
            ),
            "com.google.android.googlequicksearchbox" to setOf(
                "f0fd6c5b410f25cb25c3b53346c8972fae30f8ee7411df910480ad6b2d60db83",
            ),
        )
    }
}

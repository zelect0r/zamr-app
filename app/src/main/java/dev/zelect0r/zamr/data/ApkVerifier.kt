package dev.zelect0r.zamr.data

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.SigningInfo
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Verifies that a downloaded APK is signed with the same certificate as the
 * installed app. Android only installs such updates anyway, but checking up
 * front gives a clear error instead of a generic installer failure.
 */
object ApkVerifier {

    /** SHA-256 of the installed app's signing certificate, lowercase hex. */
    fun installedCertificateSha256(context: Context): String? = try {
        signingCertificateBytes(context, context.packageName)?.let(Hashes::sha256)
    } catch (_: Exception) {
        null
    }

    /** SHA-256 of [apkPath]'s signing certificate, lowercase hex. */
    fun archiveCertificateSha256(context: Context, apkPath: String): String? = try {
        signingCertificateBytesFromArchive(context, apkPath)?.let(Hashes::sha256)
    } catch (_: Exception) {
        null
    }

    /** True when the APK exists and carries the installed app's signer. */
    fun hasSameSigner(context: Context, apkPath: String): Boolean {
        val installed = installedCertificateSha256(context) ?: return false
        val candidate = archiveCertificateSha256(context, apkPath) ?: return false
        return installed.equals(candidate, ignoreCase = true)
    }

    @Suppress("DEPRECATION")
    private fun signingCertificateBytes(context: Context, packageName: String): ByteArray? {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            signingBytes(info.signingInfo)?.let { return it }
        }
        val legacy = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
        return legacy.signatures?.firstOrNull()?.toByteArray()
    }

    @Suppress("DEPRECATION")
    private fun signingCertificateBytesFromArchive(context: Context, apkPath: String): ByteArray? {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val flags = PackageManager.PackageInfoFlags.of(
                PackageManager.GET_SIGNING_CERTIFICATES.toLong(),
            )
            val info = pm.getPackageArchiveInfo(apkPath, flags) ?: return null
            signingBytes(info.signingInfo)?.let { return it }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
                ?: return null
            signingBytes(info.signingInfo)?.let { return it }
        }
        val legacy = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES) ?: return null
        return legacy.signatures?.firstOrNull()?.toByteArray()
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun signingBytes(info: SigningInfo?): ByteArray? =
        info?.apkContentsSigners?.firstOrNull()?.toByteArray()
}

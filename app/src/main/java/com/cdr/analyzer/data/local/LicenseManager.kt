package com.cdr.analyzer.data.local

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import com.cdr.analyzer.ui.theme.FontScaleOption
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Offline device-locked HMAC-SHA256 licensing & accessibility preferences manager.
 * Once activated on a device, the license remains stored locally in SharedPreferences.
 */
object LicenseManager {

    private const val LICENSE_PREFS = "cdr_license_prefs"
    private const val KEY_ACTIVATED = "is_activated"
    private const val KEY_STORED_KEY = "activation_key"
    private const val KEY_DEVICE_ID = "bound_device_id"
    private const val KEY_TIER = "license_tier"
    private const val KEY_ACTIVATED_AT = "activated_at"

    private const val UI_PREFS = "cdr_ui_prefs"
    private const val KEY_FONT_SCALE = "font_scale_option"

    // Shared HMAC secret mirrored inside the companion developer KeyGen app.
    private const val HMAC_SECRET = "BCPRO-ZSS-OFFLINE-HMAC-V1-2026-SECRET-KEY-98F4A2"

    data class LicenseState(
        val isActivated: Boolean,
        val deviceId: String,
        val tier: String? = null,
        val activationKey: String? = null,
        val activatedAt: Long = 0L
    )

    @SuppressLint("HardwareIds")
    fun computeDeviceId(context: Context): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty().ifBlank { "UNKNOWN-ANDROID-ID" }
        val fingerprint = "${Build.MANUFACTURER}|${Build.MODEL}|${Build.BRAND}|$androidId"
        return computeDeviceIdFromFingerprint(fingerprint)
    }

    /** Pure Kotlin helper so unit tests can verify deterministic Device ID generation. */
    fun computeDeviceIdFromFingerprint(fingerprint: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(fingerprint.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02X".format(it) }
        return "CDR-${hex.substring(0, 4)}-${hex.substring(4, 8)}-${hex.substring(8, 12)}"
    }

    /** Generates a deterministic HMAC-SHA256 key for the given Device ID and tier (PRO / STD). */
    fun generateActivationKey(deviceId: String, tier: String = "PRO"): String {
        val cleanId = normalizeDeviceId(deviceId)
        val cleanTier = if (tier.uppercase() == "STD") "STD" else "PRO"
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(HMAC_SECRET.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val raw = mac.doFinal("$cleanId|$cleanTier".toByteArray(Charsets.UTF_8))
        val hex = raw.joinToString("") { "%02X".format(it) }
        val prefix = if (cleanTier == "STD") "CDRSTD" else "CDRPRO"
        return "$prefix-${hex.substring(0, 4)}-${hex.substring(4, 8)}-${hex.substring(8, 12)}"
    }

    /** Verifies whether the supplied activation key matches this Device ID. Returns tier ("PRO"/"STD") or null. */
    fun verifyActivationKey(deviceId: String, inputKey: String): String? {
        val normalizedInput = inputKey.trim().uppercase().replace(" ", "")
        val expectedPro = generateActivationKey(deviceId, "PRO")
        if (constantTimeEquals(normalizedInput, expectedPro)) return "PRO"
        val expectedStd = generateActivationKey(deviceId, "STD")
        if (constantTimeEquals(normalizedInput, expectedStd)) return "STD"
        return null
    }

    fun getLicenseState(context: Context): LicenseState {
        val currentDeviceId = computeDeviceId(context)
        val prefs = context.getSharedPreferences(LICENSE_PREFS, Context.MODE_PRIVATE)
        val savedKey = prefs.getString(KEY_STORED_KEY, null)
        val savedDeviceId = prefs.getString(KEY_DEVICE_ID, null)
        val savedFlag = prefs.getBoolean(KEY_ACTIVATED, false)
        if (savedFlag && savedKey != null && savedDeviceId == currentDeviceId) {
            val verifiedTier = verifyActivationKey(currentDeviceId, savedKey)
            if (verifiedTier != null) {
                return LicenseState(
                    isActivated = true,
                    deviceId = currentDeviceId,
                    tier = verifiedTier,
                    activationKey = savedKey,
                    activatedAt = prefs.getLong(KEY_ACTIVATED_AT, 0L)
                )
            }
        }
        return LicenseState(isActivated = false, deviceId = currentDeviceId)
    }

    fun tryActivate(context: Context, inputKey: String): Result<LicenseState> {
        val deviceId = computeDeviceId(context)
        val tier = verifyActivationKey(deviceId, inputKey)
            ?: return Result.failure(IllegalArgumentException("Invalid activation key for this Device ID."))
        val normalizedKey = inputKey.trim().uppercase().replace(" ", "")
        val now = System.currentTimeMillis()
        context.getSharedPreferences(LICENSE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACTIVATED, true)
            .putString(KEY_STORED_KEY, normalizedKey)
            .putString(KEY_DEVICE_ID, deviceId)
            .putString(KEY_TIER, tier)
            .putLong(KEY_ACTIVATED_AT, now)
            .apply()
        return Result.success(
            LicenseState(
                isActivated = true,
                deviceId = deviceId,
                tier = tier,
                activationKey = normalizedKey,
                activatedAt = now
            )
        )
    }

    // ---- Accessibility Font Scale Persistence ----

    fun getFontScaleOption(context: Context): FontScaleOption {
        val code = context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_FONT_SCALE, FontScaleOption.NORMAL.code)
        return FontScaleOption.entries.firstOrNull { it.code == code } ?: FontScaleOption.NORMAL
    }

    fun setFontScaleOption(context: Context, option: FontScaleOption) {
        context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FONT_SCALE, option.code)
            .apply()
    }

    private fun normalizeDeviceId(id: String): String = id.trim().uppercase().replace(" ", "")

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }
}

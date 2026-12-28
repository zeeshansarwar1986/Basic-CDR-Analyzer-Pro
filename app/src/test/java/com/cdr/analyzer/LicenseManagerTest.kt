package com.cdr.analyzer

import com.cdr.analyzer.data.local.LicenseManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LicenseManagerTest {

    @Test
    fun deterministicDeviceIdAndKeyVerification() {
        val deviceA = LicenseManager.computeDeviceIdFromFingerprint("Samsung|SM-A546|samsung|1234567890abcdef")
        val deviceB = LicenseManager.computeDeviceIdFromFingerprint("Xiaomi|RedmiNote13|Redmi|fedcba0987654321")

        assertTrue(deviceA.startsWith("CDR-"))
        assertTrue(deviceB.startsWith("CDR-"))
        assertNotEquals(deviceA, deviceB)

        val proKeyA = LicenseManager.generateActivationKey(deviceA, "PRO")
        val stdKeyA = LicenseManager.generateActivationKey(deviceA, "STD")
        assertTrue(proKeyA.startsWith("CDRPRO-"))
        assertTrue(stdKeyA.startsWith("CDRSTD-"))

        assertEquals("PRO", LicenseManager.verifyActivationKey(deviceA, proKeyA))
        assertEquals("STD", LicenseManager.verifyActivationKey(deviceA, stdKeyA))
        // Case/whitespace tolerance
        assertEquals("PRO", LicenseManager.verifyActivationKey(deviceA, " ${proKeyA.lowercase()} "))

        // Wrong device must be rejected!
        assertNull(LicenseManager.verifyActivationKey(deviceB, proKeyA))
        // Tampered key must be rejected!
        assertNull(LicenseManager.verifyActivationKey(deviceA, "CDRPRO-0000-0000-0000"))
    }
}

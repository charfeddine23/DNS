package com.example

import com.example.utils.UpdateManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateSignatureCompatibilityTest {

    @Test
    fun `identical current signing certificates are compatible`() {
        val installed = UpdateManager.SigningCertSet(
            currentSigners = setOf("a1b2c3d4e5f60011"),
            certificateHistory = emptySet()
        )
        val archive = UpdateManager.SigningCertSet(
            currentSigners = setOf("a1b2c3d4e5f60011"),
            certificateHistory = emptySet()
        )

        assertTrue(UpdateManager.areSigningCertsCompatible(installed, archive))
    }

    @Test
    fun `apk v3 key rotation lineage is recognized as compatible`() {
        val installed = UpdateManager.SigningCertSet(
            currentSigners = setOf("old_key_sha256_0011"),
            certificateHistory = emptySet()
        )
        val rotatedArchive = UpdateManager.SigningCertSet(
            currentSigners = setOf("new_rotated_key_9988"),
            certificateHistory = setOf("old_key_sha256_0011", "new_rotated_key_9988")
        )

        assertTrue(UpdateManager.areSigningCertsCompatible(installed, rotatedArchive))

        val installedWithHistory = UpdateManager.SigningCertSet(
            currentSigners = setOf("new_rotated_key_9988"),
            certificateHistory = setOf("old_key_sha256_0011", "new_rotated_key_9988")
        )
        val olderSameLineage = UpdateManager.SigningCertSet(
            currentSigners = setOf("old_key_sha256_0011"),
            certificateHistory = emptySet()
        )
        assertTrue(UpdateManager.areSigningCertsCompatible(installedWithHistory, olderSameLineage))
    }

    @Test
    fun `unrelated signing certificates are detected as mismatch`() {
        val installed = UpdateManager.SigningCertSet(
            currentSigners = setOf("debug_cert_11223344"),
            certificateHistory = setOf("debug_cert_11223344")
        )
        val archive = UpdateManager.SigningCertSet(
            currentSigners = setOf("release_cert_aabbccdd"),
            certificateHistory = setOf("release_cert_aabbccdd")
        )

        assertFalse(UpdateManager.areSigningCertsCompatible(installed, archive))
    }

    @Test
    fun `empty archive certificate set fails closed`() {
        val installed = UpdateManager.SigningCertSet(
            currentSigners = setOf("debug_cert_11223344"),
            certificateHistory = emptySet()
        )
        val emptyArchive = UpdateManager.SigningCertSet(
            currentSigners = emptySet(),
            certificateHistory = emptySet()
        )

        assertFalse(UpdateManager.areSigningCertsCompatible(installed, emptyArchive))
    }

    @Test
    fun `formatCertShort and sanitizeApkFileName produce clean predictable output`() {
        assertEquals("A1B2:C3D4", UpdateManager.formatCertShort("a1b2c3d4e5f6"))
        assertEquals("Vortex_DNS_1.0.9.apk", UpdateManager.sanitizeApkFileName("Vortex DNS 1.0.9.apk"))
        assertEquals("Vortex-DNS-update.apk", UpdateManager.sanitizeApkFileName("   "))
    }
}

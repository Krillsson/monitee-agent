package com.krillsson.sysapi.pairing

import io.kotest.matchers.shouldBe
import okhttp3.tls.HeldCertificate
import okio.ByteString.Companion.toByteString
import org.junit.jupiter.api.Test

class CertificateFingerprintTest {

    @Test
    fun `is the unpadded base64url sha-256 of the encoded certificate`() {
        // Given
        val certificate = HeldCertificate.Builder().certificateAuthority(0).build().certificate

        // When
        val fingerprint = certificate.sha256Fingerprint()

        // Then
        fingerprint shouldBe certificate.encoded.toByteString().sha256().base64Url().trimEnd('=')
        fingerprint.length shouldBe 43
    }
}

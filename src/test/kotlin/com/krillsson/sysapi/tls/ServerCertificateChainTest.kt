package com.krillsson.sysapi.tls

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import okhttp3.tls.HeldCertificate
import org.junit.jupiter.api.Test
import java.security.KeyStore

class ServerCertificateChainTest {

    private val password = "secret".toCharArray()
    private val ca = HeldCertificate.Builder().certificateAuthority(0).build()
    private val leaf = HeldCertificate.Builder().signedBy(ca).build()

    private fun keyStore(vararg serverChain: HeldCertificate): KeyStore = KeyStore.getInstance("JKS").apply {
        load(null, null)
        setKeyEntry("ca", ca.keyPair.private, password, arrayOf(ca.certificate))
        setKeyEntry("server", leaf.keyPair.private, password, serverChain.map { it.certificate }.toTypedArray())
    }

    @Test
    fun `appends the ca to a server chain holding only the leaf`() {
        // Given
        val store = keyStore(leaf)

        // When
        val upgraded = ServerCertificateChain.includeCa(store, "server", "ca", password)

        // Then
        upgraded shouldBe true
        store.getCertificateChain("server").toList() shouldContainExactly listOf(leaf.certificate, ca.certificate)
        store.getKey("server", password) shouldBe leaf.keyPair.private
    }

    @Test
    fun `leaves a chain that already holds the ca alone`() {
        // Given
        val store = keyStore(leaf, ca)

        // When
        val upgraded = ServerCertificateChain.includeCa(store, "server", "ca", password)

        // Then
        upgraded shouldBe false
        store.getCertificateChain("server").toList() shouldContainExactly listOf(leaf.certificate, ca.certificate)
    }

    @Test
    fun `leaves a leaf the ca did not sign alone`() {
        // Given
        val otherCa = HeldCertificate.Builder().certificateAuthority(0).build()
        val store = keyStore(leaf).apply {
            setKeyEntry("ca", otherCa.keyPair.private, password, arrayOf(otherCa.certificate))
        }

        // When
        val upgraded = ServerCertificateChain.includeCa(store, "server", "ca", password)

        // Then
        upgraded shouldBe false
        store.getCertificateChain("server").toList() shouldContainExactly listOf(leaf.certificate)
    }
}

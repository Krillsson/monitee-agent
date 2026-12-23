package com.krillsson.sysapi.tls

import java.security.KeyStore
import java.security.cert.X509Certificate

object ServerCertificateChain {

    fun includeCa(keyStore: KeyStore, serverAlias: String, caAlias: String, password: CharArray): Boolean {
        val chain = keyStore.getCertificateChain(serverAlias).orEmpty()
        val leaf = chain.singleOrNull() as X509Certificate?
        val ca = keyStore.getCertificate(caAlias) as X509Certificate?
        val missingCa = leaf != null && ca != null && leaf.isSignedBy(ca)
        if (missingCa) {
            keyStore.setKeyEntry(serverAlias, keyStore.getKey(serverAlias, password), password, arrayOf(leaf, ca))
        }
        return missingCa
    }

    private fun X509Certificate.isSignedBy(issuer: X509Certificate): Boolean =
        runCatching { verify(issuer.publicKey) }.isSuccess
}

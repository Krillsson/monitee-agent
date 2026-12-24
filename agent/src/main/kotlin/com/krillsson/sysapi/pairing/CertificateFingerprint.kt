package com.krillsson.sysapi.pairing

import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Base64

fun X509Certificate.sha256Fingerprint(): String =
    Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(encoded))

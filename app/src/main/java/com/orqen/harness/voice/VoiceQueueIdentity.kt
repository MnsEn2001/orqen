package com.orqen.harness.voice

import java.security.MessageDigest

internal fun voiceQueueDigest(data: String): String = MessageDigest.getInstance("SHA-256")
    .digest(data.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }

package com.example.myaichatbox.data

import com.jcraft.jsch.JSch
import com.jcraft.jsch.KeyPair
import java.io.ByteArrayOutputStream
import java.io.File

object SshKeyManager {
    data class GeneratedKey(
        val privateKeyPem: ByteArray,
        val publicKeyOpenSsh: String
    )

    fun generateRsa(comment: String = "android@myaichatbox"): GeneratedKey {
        val jsch = JSch()
        val keyPair = KeyPair.genKeyPair(jsch, KeyPair.RSA, 2048)

        val privBuf = ByteArrayOutputStream()
        keyPair.writePrivateKey(privBuf)

        val pubBuf = ByteArrayOutputStream()
        keyPair.writePublicKey(pubBuf, comment)
        val pubKey = pubBuf.toString("UTF-8").trim()

        keyPair.dispose()

        return GeneratedKey(privBuf.toByteArray(), pubKey)
    }

    fun savePrivateKeyToFile(privateKey: ByteArray, file: File) {
        file.parentFile?.mkdirs()
        file.writeBytes(privateKey)
        try {
            file.setReadable(false, false)
            file.setReadable(true, true)
            file.setWritable(false, false)
            file.setWritable(true, true)
        } catch (_: Exception) {
        }
    }
}

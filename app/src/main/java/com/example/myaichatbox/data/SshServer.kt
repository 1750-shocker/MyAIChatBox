package com.example.myaichatbox.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class SshServer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val port: Int = 22,
    val username: String,
    val password: String = "",
    val hasKey: Boolean = false,
    val publicKey: String = ""
)

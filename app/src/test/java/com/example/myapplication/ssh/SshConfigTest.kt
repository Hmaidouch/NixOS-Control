package com.example.myapplication.ssh

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SshConfigTest {

    @Test
    fun defaultConfig_isNotConfigured() {
        assertFalse(SshConfig().isConfigured())
    }

    @Test
    fun passwordConfig_requiresHostAndUsername() {
        assertFalse(SshConfig(host = "server.local").isConfigured())
        assertFalse(SshConfig(username = "admin").isConfigured())
        assertFalse(SshConfig(host = "   ", username = "admin").isConfigured())
        assertTrue(SshConfig(host = "server.local", username = "admin").isConfigured())
    }

    @Test
    fun keyConfig_requiresPrivateKeyPath() {
        val missingKey = SshConfig(
            host = "server.local",
            username = "admin",
            useSshKey = true
        )
        assertFalse(missingKey.isConfigured())

        val blankKey = missingKey.copy(privateKeyPath = "   ")
        assertFalse(blankKey.isConfigured())

        val validKey = missingKey.copy(privateKeyPath = "/data/ssh_private_key")
        assertTrue(validKey.isConfigured())
    }

    @Test
    fun keyConfig_doesNotRequirePasswordFields() {
        val config = SshConfig(
            host = "server.local",
            port = 2222,
            username = "admin",
            password = "",
            sudoPassword = "sudo-secret",
            useSshKey = true,
            privateKeyPath = "/data/ssh_private_key",
            privateKeyPassphrase = ""
        )
        assertTrue(config.isConfigured())
    }
}

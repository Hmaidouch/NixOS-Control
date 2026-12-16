package com.example.myapplication.ssh

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.schmizz.sshj.SSHClient
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.IOException
import java.security.Security

class SshClientManager private constructor(
    private val securityHelper: SecurityHelper
) {

    private val mutex = Mutex()
    private var client: SSHClient? = null
    private var activeConfig: SshConfig? = null

    init {
        setupBouncyCastle()
    }

    private fun setupBouncyCastle() {
        // Remove existing BC if any to avoid conflicts
        Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
        Security.addProvider(BouncyCastleProvider())
    }

    suspend fun executeCommand(config: SshConfig, command: String, useSudo: Boolean = false): Result<String> = withContext(Dispatchers.IO) {
        // Reuse one SSH connection and serialize commands so concurrent requests
        // (volume + Firefox status + action buttons) do not race on the same client.
        mutex.withLock {
            val reusedConnection = isConnectionActive(config)
            try {
                runCommand(config, command, useSudo)
            } catch (e: CancellationException) {
                disconnectInternal()
                throw e
            } catch (e: Exception) {
                // Drop a broken/stale connection. If the failure happened on a reused
                // (possibly idle-closed) connection, reconnect and retry once.
                disconnectInternal()
                if (!reusedConnection) {
                    Result.failure(e)
                } else {
                    try {
                        runCommand(config, command, useSudo)
                    } catch (retryError: CancellationException) {
                        disconnectInternal()
                        throw retryError
                    } catch (retryError: Exception) {
                        disconnectInternal()
                        Result.failure(retryError)
                    }
                }
            }
        }
    }

    private fun runCommand(config: SshConfig, command: String, useSudo: Boolean): Result<String> {
        val ssh = ensureConnected(config)
        return ssh.startSession().use { session ->
            val finalCommand = if (useSudo) {
                // Read the password from stdin (-S) instead of putting it on the
                // command line through echo. The password is never visible in ps.
                "sudo -S -p '' $command"
            } else {
                command
            }

            val cmd = session.exec(finalCommand)
            if (useSudo) {
                // Send the sudo password over the session stdin and close it (EOF)
                // so sudo executes the command. This also supports passwords that
                // contain quotes or shell special characters.
                cmd.outputStream.use { stdin ->
                    stdin.write("${config.sudoPassword}\n".toByteArray(Charsets.UTF_8))
                    stdin.flush()
                }
            }
            val output = cmd.inputStream.bufferedReader().readText()
            val error = cmd.errorStream.bufferedReader().readText()
            cmd.join()

            if (cmd.exitStatus == 0) {
                Result.success(output)
            } else {
                Result.failure(IOException("Command failed with exit code ${cmd.exitStatus}: $error"))
            }
        }
    }

    suspend fun disconnect() = withContext(Dispatchers.IO) {
        mutex.withLock {
            disconnectInternal()
        }
    }

    private fun isConnectionActive(config: SshConfig): Boolean {
        val existing = client ?: return false
        return activeConfig == config &&
            existing.isConnected &&
            existing.isAuthenticated
    }

    private fun ensureConnected(config: SshConfig): SSHClient {
        val existing = client
        if (existing != null && isConnectionActive(config)) {
            return existing
        }

        disconnectInternal()
        val newClient = createClient(config)
        client = newClient
        activeConfig = config
        return newClient
    }

    private fun createClient(config: SshConfig): SSHClient {
        val newClient = SSHClient()
        try {
            val resolvedHost = if (config.host.endsWith(".local")) {
                // محاولة حل العنوان يدوياً أو استخدام الـ IP المباشر إذا فشل
                try {
                    java.net.InetAddress.getByName(config.host).hostAddress ?: config.host
                } catch (e: Exception) {
                    config.host
                }
            } else {
                config.host
            }

            newClient.addHostKeyVerifier(
                TrustOnFirstUseHostKeyVerifier(config.host, config.port, securityHelper)
            )
            newClient.connectTimeout = 5000
            newClient.timeout = 10000
            newClient.connect(resolvedHost, config.port)

            if (config.useSshKey) {
                if (config.privateKeyPath.isBlank()) {
                    throw IOException("SSH private key is not configured")
                }
                if (config.privateKeyPassphrase.isNotEmpty()) {
                    newClient.authPublickey(
                        config.username,
                        newClient.loadKeys(config.privateKeyPath, config.privateKeyPassphrase)
                    )
                } else {
                    newClient.authPublickey(config.username, config.privateKeyPath)
                }
            } else {
                newClient.authPassword(config.username, config.password)
            }
            return newClient
        } catch (e: Exception) {
            try {
                newClient.close()
            } catch (_: Exception) {
                // Ignore cleanup errors
            }
            throw e
        }
    }

    private fun disconnectInternal() {
        val oldClient = client
        client = null
        activeConfig = null
        if (oldClient != null) {
            try {
                oldClient.close()
            } catch (_: Exception) {
                // Ignore disconnect errors
            }
        }
    }

    companion object {
        @Volatile
        private var instance: SshClientManager? = null

        fun getInstance(securityHelper: SecurityHelper): SshClientManager =
            instance ?: synchronized(this) {
                instance ?: SshClientManager(securityHelper).also { instance = it }
            }
    }
}

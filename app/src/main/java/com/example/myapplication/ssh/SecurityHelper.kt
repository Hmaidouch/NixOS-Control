package com.example.myapplication.ssh

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.myapplication.R
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

class SecurityHelper(context: Context) {
    private val appContext = context.applicationContext
    private val resourcesContext = context
    private val masterKey = MasterKey.Builder(appContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val sharedPreferences = EncryptedSharedPreferences.create(
        appContext,
        "secure_ssh_prefs",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun saveConfig(config: SshConfig) {
        sharedPreferences.edit().apply {
            putString("host", config.host)
            putInt("port", config.port)
            putString("username", config.username)
            putString("password", config.password)
            putString("sudoPassword", config.sudoPassword)
            putBoolean("useSshKey", config.useSshKey)
            putString("privateKeyPath", config.privateKeyPath)
            putString("privateKeyPassphrase", config.privateKeyPassphrase)
            apply()
        }
    }

    fun getConfig(): SshConfig {
        return SshConfig(
            host = sharedPreferences.getString("host", "") ?: "",
            port = sharedPreferences.getInt("port", 22),
            username = sharedPreferences.getString("username", "") ?: "",
            password = sharedPreferences.getString("password", "") ?: "",
            sudoPassword = sharedPreferences.getString("sudoPassword", "") ?: "",
            useSshKey = sharedPreferences.getBoolean("useSshKey", false),
            privateKeyPath = sharedPreferences.getString("privateKeyPath", "") ?: "",
            privateKeyPassphrase = sharedPreferences.getString("privateKeyPassphrase", "") ?: ""
        )
    }

    fun importPrivateKey(contentResolver: ContentResolver, uri: Uri): Result<String> = runCatching {
        val target = File(appContext.filesDir, "ssh_private_key")
        val temp = File(appContext.filesDir, "ssh_private_key.tmp")

        val input = contentResolver.openInputStream(uri)
            ?: throw IOException(resourcesContext.getString(R.string.error_open_key_file))
        input.use { source ->
            FileOutputStream(temp).use { destination ->
                source.copyTo(destination)
                destination.fd.sync()
            }
        }

        if (temp.length() == 0L) {
            temp.delete()
            throw IOException(resourcesContext.getString(R.string.error_empty_key_file))
        }

        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }

        target.absolutePath
    }

    private fun hostKeyPrefKey(host: String, port: Int): String =
        "host_key_${host.trim().lowercase()}:$port"

    fun getHostKeyFingerprint(host: String, port: Int): String? =
        sharedPreferences.getString(hostKeyPrefKey(host, port), null)

    fun saveHostKeyFingerprint(host: String, port: Int, fingerprint: String) {
        sharedPreferences.edit()
            .putString(hostKeyPrefKey(host, port), fingerprint)
            .apply()
    }

    fun clearHostKeyFingerprint(host: String, port: Int) {
        sharedPreferences.edit()
            .remove(hostKeyPrefKey(host, port))
            .apply()
    }
}

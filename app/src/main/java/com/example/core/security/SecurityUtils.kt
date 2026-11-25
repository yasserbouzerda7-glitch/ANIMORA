package com.example.core.security

import android.net.Uri
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PasswordHasher {
  private const val ITERATIONS = 120_000
  private const val KEY_LENGTH_BITS = 256
  private const val SALT_BYTES = 16

  fun hashPassword(password: String): String {
    val salt = ByteArray(SALT_BYTES)
    SecureRandom().nextBytes(salt)
    val hash = pbkdf2(password.toCharArray(), salt)
    val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
    val hashB64 = Base64.encodeToString(hash, Base64.NO_WRAP)
    return "$ITERATIONS:$saltB64:$hashB64"
  }

  fun verifyPassword(password: String, stored: String): Boolean {
    val parts = stored.split(":")
    if (parts.size != 3) return false
    val iterations = parts[0].toIntOrNull() ?: return false
    val salt = Base64.decode(parts[1], Base64.NO_WRAP)
    val expectedHash = Base64.decode(parts[2], Base64.NO_WRAP)
    val actualHash = pbkdf2(password.toCharArray(), salt, iterations)
    return MessageDigest.isEqual(expectedHash, actualHash)
  }

  private fun pbkdf2(
    password: CharArray,
    salt: ByteArray,
    iterations: Int = ITERATIONS,
  ): ByteArray {
    val spec = PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    return factory.generateSecret(spec).encoded
  }
}

object UrlSafetyValidator {
  private val blockedHosts =
    setOf("localhost", "127.0.0.1", "0.0.0.0", "169.254.169.254", "[::1]")

  fun isSafeHttpsUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty() || trimmed.length > 2048) return false
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase() ?: return false
    if (host in blockedHosts) return false
    if (host.startsWith("10.") || host.startsWith("192.168.") || isPrivate172(host)) {
      return false
    }
    return true
  }

  private fun isPrivate172(host: String): Boolean {
    if (!host.startsWith("172.")) return false
    val secondOctet = host.removePrefix("172.").substringBefore(".").toIntOrNull() ?: return false
    return secondOctet in 16..31
  }
}

package com.family.remotewave

import java.net.URI
import java.net.IDN
import java.security.MessageDigest

object Urls {
 fun navigationAllowed(raw: String): Boolean = raw == "about:blank" || (runCatching { URI(raw).scheme?.lowercase() }.getOrNull() in listOf("http", "https") && clean(raw) != null)
 fun clean(text: String): String? {
  if (text.length > 8192 || text.trim().any { it.code < 32 && it != ' ' }) return null
  var raw = text.trim()
  val match = Regex("https?://[^\\s，。<>]+", RegexOption.IGNORE_CASE).find(raw)
  if (match != null) raw = match.value
  else if (!raw.contains("://") && !raw.contains(' ') && (raw.contains('.') || raw.startsWith("["))) raw = "https://$raw"
  return runCatching {
   val u = URI(raw)
   require(u.scheme.lowercase() in listOf("http", "https"))
   require(u.rawUserInfo == null && u.rawAuthority != null && !u.rawAuthority.contains('@'))
   val authority = u.rawAuthority
   val host = if (authority.startsWith("[")) authority.substringBefore(']') + "]" else authority.substringBefore(':')
   val suffix = authority.removePrefix(host)
   require(suffix.isEmpty() || (suffix.startsWith(':') && suffix.drop(1).toInt() in 1..65535))
   val ascii = if (host.startsWith("[")) { require(URI("http://$host").host != null); host } else IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES).lowercase().also { require(it.isNotBlank() && !it.startsWith('.') && !it.endsWith("..")) }
   val path = u.rawPath.takeUnless { it.isNullOrEmpty() } ?: "/"
   "${u.scheme.lowercase()}://$ascii$suffix$path" + (u.rawQuery?.let { "?$it" } ?: "") + (u.rawFragment?.let { "#$it" } ?: "")
  }.getOrNull()
 }
}
class ConfirmPress {
 private var since: Long? = null
 private var held = false
 val active: Boolean get() = since != null
 fun down(now: Long) { if (since == null) { since = now; held = false } }
 fun longPress(now: Long): Boolean { if (since != null && !held && now - since!! >= 500) { held = true; return true }; return false }
 fun up(now: Long): Boolean { val tap = since != null && !held && now - since!! < 500; reset(); return tap }
 fun reset() { since = null; held = false }
}
fun remoteStatus(token: String, authorization: String?, expectedHost: String, host: String?, origin: String?, length: Int): Int {
 if (host != expectedHost || origin != "http://$expectedHost") return 403
 if (!MessageDigest.isEqual("Bearer $token".toByteArray(), (authorization ?: "").toByteArray())) return 401
 if (length !in 1..16384) return 413
 return 200
}

package com.example.data

import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * DNS-over-HTTPS resolver using domestic-friendly endpoints (Alidns direct IP & Tencent DNSPod)
 * to avoid carrier DNS hijacking on video API domains, with TTL caching and SYSTEM fallback.
 */
class SmartDohDns : Dns {

  private data class CacheEntry(
    val addresses: List<InetAddress>,
    val expiresAtMs: Long,
  )

  private val cache = ConcurrentHashMap<String, CacheEntry>()

  private val bootstrapClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .dns(Dns.SYSTEM)
      .connectTimeout(3, TimeUnit.SECONDS)
      .readTimeout(3, TimeUnit.SECONDS)
      .build()
  }

  private val dohHosts = setOf("223.5.5.5", "doh.pub", "dns.alidns.com")

  override fun lookup(hostname: String): List<InetAddress> {
    val cleanHost = hostname.trim().lowercase()
    if (cleanHost.isEmpty() || cleanHost in dohHosts || looksLikeIp(cleanHost)) {
      return Dns.SYSTEM.lookup(hostname)
    }

    val now = System.currentTimeMillis()
    cache[cleanHost]?.let { entry ->
      if (entry.expiresAtMs > now && entry.addresses.isNotEmpty()) {
        return entry.addresses
      }
    }

    val dohAddresses =
      resolveViaDoh("https://223.5.5.5/resolve?name=$cleanHost&type=A")
        .ifEmpty { resolveViaDoh("https://doh.pub/resolve?name=$cleanHost&type=A") }

    if (dohAddresses.isNotEmpty()) {
      cache[cleanHost] = CacheEntry(dohAddresses, now + CACHE_TTL_MS)
      return dohAddresses
    }

    return Dns.SYSTEM.lookup(hostname)
  }

  private fun resolveViaDoh(url: String): List<InetAddress> =
    runCatching {
      val req =
        Request.Builder()
          .url(url)
          .header("Accept", "application/dns-json")
          .build()
      bootstrapClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use emptyList()
        val body = resp.body?.string().orEmpty()
        if (body.isBlank()) return@use emptyList()
        val json = JSONObject(body)
        val answers = json.optJSONArray("Answer") ?: return@use emptyList()
        buildList {
          for (i in 0 until answers.length()) {
            val ans = answers.optJSONObject(i) ?: continue
            // DNS type 1 = IPv4 A record
            if (ans.optInt("type", 0) != 1) continue
            val ip = ans.optString("data").trim()
            if (looksLikeIp(ip) && !isPoisonedIp(ip)) {
              runCatching { InetAddress.getByName(ip) }.getOrNull()?.let { add(it) }
            }
          }
        }
      }
    }.getOrDefault(emptyList())

  private fun looksLikeIp(value: String): Boolean =
    Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(value)

  private fun isPoisonedIp(ip: String): Boolean =
    ip == "0.0.0.0" || ip.startsWith("127.")

  companion object {
    private const val CACHE_TTL_MS = 5 * 60 * 1000L
  }
}

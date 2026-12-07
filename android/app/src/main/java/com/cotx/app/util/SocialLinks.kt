package com.cotx.app.util

import android.net.Uri

/**
 * Öğretmen profilindeki sosyal medya bağlantıları.
 * Kullanıcı ya kullanıcı adını (@ile ya da @siz) ya da tam bağlantıyı yazar; her ikisi de
 * platformun kendi alan adına giden https bağlantısına çevrilir. Başka bir siteye giden
 * bağlantılar kabul edilmez (öğrencileri bilinmeyen sitelere yönlendirmeyi önler).
 * Aynı kural firestore.rules içinde de uygulanır.
 */
object SocialLinks {

    enum class Platform(val key: String, val label: String, val hosts: List<String>) {
        YOUTUBE("youtube", "YouTube", listOf("youtube.com", "youtu.be")),
        INSTAGRAM("instagram", "Instagram", listOf("instagram.com")),
        TIKTOK("tiktok", "TikTok", listOf("tiktok.com")),
        X("x", "X", listOf("x.com", "twitter.com"));

        fun profileUrl(username: String): String = when (this) {
            YOUTUBE -> "https://www.youtube.com/@$username"
            INSTAGRAM -> "https://www.instagram.com/$username"
            TIKTOK -> "https://www.tiktok.com/@$username"
            X -> "https://x.com/$username"
        }
    }

    private val usernameRegex = Regex("^[A-Za-z0-9._-]{1,50}$")
    private const val MAX_URL_LENGTH = 200

    sealed interface Result {
        object Empty : Result
        data class Valid(val url: String) : Result
        data class Invalid(val message: String) : Result
    }

    fun normalize(platform: Platform, rawInput: String): Result {
        val input = rawInput.trim()
        if (input.isEmpty()) return Result.Empty

        val looksLikeUrl = input.contains("/") || input.contains(".com", ignoreCase = true) || input.contains("youtu.be", ignoreCase = true)
        if (!looksLikeUrl) {
            val username = input.removePrefix("@")
            return if (usernameRegex.matches(username)) {
                Result.Valid(platform.profileUrl(username))
            } else {
                Result.Invalid("${platform.label} kullanıcı adı geçersiz.")
            }
        }

        val withScheme = if (input.startsWith("http://", true) || input.startsWith("https://", true)) input else "https://$input"
        val uri = runCatching { Uri.parse(withScheme) }.getOrNull()
        val host = uri?.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.")
        if (uri == null || host == null || host !in platform.hosts) {
            return Result.Invalid("Bu bağlantı bir ${platform.label} bağlantısı değil.")
        }
        val path = uri.encodedPath.orEmpty()
        val query = uri.encodedQuery?.let { "?$it" }.orEmpty()
        // Her zaman https ve platformun ana alan adı (firestore.rules ile aynı biçim)
        val canonicalHost = when (host) {
            "youtu.be" -> "youtu.be"
            "x.com", "twitter.com" -> "x.com"
            else -> "www.$host"
        }
        if (path.length <= 1) return Result.Invalid("${platform.label} bağlantısında profil adı yok.")
        val url = "https://$canonicalHost$path$query"
        return if (url.length <= MAX_URL_LENGTH) Result.Valid(url)
        else Result.Invalid("${platform.label} bağlantısı çok uzun.")
    }

    /** Kayıtlı URL'den kullanıcıya gösterilecek kısa ad (ör. "@ahmethoca") */
    fun displayHandle(url: String): String {
        val segment = runCatching { Uri.parse(url).pathSegments.firstOrNull() }.getOrNull().orEmpty()
        return when {
            segment.isEmpty() -> url.removePrefix("https://")
            segment.startsWith("@") -> segment
            else -> "@$segment"
        }
    }
}

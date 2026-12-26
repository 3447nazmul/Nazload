package com.nazneurallabs.nazload.data

/** Pure URL helpers, unit-tested. */
object Urls {

    private val URL_REGEX = Regex(
        """https?://[^\s<>"']+""",
        RegexOption.IGNORE_CASE
    )

    // Share text often drops the scheme for short links.
    private val SCHEMELESS_REGEX = Regex(
        """\b(?:vt\.tiktok\.com|vm\.tiktok\.com|youtu\.be|fb\.watch|www\.facebook\.com|m\.facebook\.com|www\.instagram\.com|www\.tiktok\.com)/[^\s<>"']+""",
        RegexOption.IGNORE_CASE
    )

    /** First http(s) URL inside shared/pasted text, or null. */
    fun extractFirstUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val capped = text.take(4096)
        val match = URL_REGEX.find(capped)
        if (match != null) {
            // Trim trailing punctuation that share text often adds.
            return match.value.trimEnd('.', ',', ')', ']', '}', '"', '\'')
        }
        val short = SCHEMELESS_REGEX.find(capped) ?: return null
        return "https://" + short.value.trimEnd('.', ',', ')', ']', '}', '"', '\'')
    }

    fun isUrl(text: String): Boolean {
        val t = text.trim()
        return t.startsWith("http://", true) || t.startsWith("https://", true)
    }

    /** Turns address-bar input into a URL or a web search. */
    fun toBrowsableUrl(input: String): String {
        val t = input.trim()
        if (t.isEmpty()) return "about:blank"
        if (isUrl(t)) return t
        val looksLikeDomain = !t.contains(' ') &&
            t.contains('.') &&
            t.substringAfterLast('.').length in 2..24
        return if (looksLikeDomain) {
            "https://$t"
        } else {
            "https://www.google.com/search?q=" +
                java.net.URLEncoder.encode(t, "UTF-8")
        }
    }

    /**
     * Removes playlist context (YouTube Mix/radio `list=RD…` etc.) so
     * info fetch and download target the single video, not a playlist.
     */
    fun stripPlaylistParams(url: String): String {
        return try {
            val uri = java.net.URI(url)
            val host = uri.host ?: return url
            if (!host.contains("youtube") && host != "youtu.be") return url
            val query = uri.rawQuery ?: return url
            val kept = query.split('&').filter { part ->
                val key = part.substringBefore('=')
                key != "list" && key != "index" && key != "start_radio"
            }
            java.net.URI(
                uri.scheme, uri.authority, uri.path,
                kept.joinToString("&").ifBlank { null }, null
            ).toString()
        } catch (e: Exception) {
            url
        }
    }

    /** True for private/loopback hosts that must never be auto-fetched. */
    fun isPrivateHost(url: String): Boolean {
        val host = runCatching { java.net.URI(url).host ?: "" }
            .getOrDefault("")
            .lowercase()
        if (host.isBlank() || host == "localhost" || host.endsWith(".local")) return true
        val parts = host.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() != null }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            return a == 10 || a == 127 || (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) || (a == 169 && b == 254) || a == 0
        }
        return host == "::1"
    }

    /** Heuristic: does this page look like a single video page? */
    fun isLikelyVideoPage(url: String): Boolean {
        val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
        val host = (uri.host ?: "").lowercase()
        val path = (uri.path ?: "").lowercase()
        return when {
            host.contains("youtube") ->
                path.startsWith("/watch") || path.startsWith("/shorts/") ||
                    path.startsWith("/live/")
            host == "youtu.be" -> path.length > 1
            host.contains("tiktok") -> path.contains("/video/") || host.startsWith("vt.") || host.startsWith("vm.")
            host.contains("instagram") ->
                path.startsWith("/reel/") || path.startsWith("/p/") || path.startsWith("/tv/")
            host.contains("facebook") || host == "fb.watch" ->
                path.contains("/watch") || path.contains("/videos/") ||
                    path.contains("/reel/") || host == "fb.watch"
            host == "x.com" || host.contains("twitter") -> path.contains("/status/")
            host.contains("vimeo") -> path.trim('/').toLongOrNull() != null
            host.contains("soundcloud") -> path.count { it == '/' } >= 2
            host.contains("dailymotion") -> path.startsWith("/video/")
            host.contains("twitch") -> path.startsWith("/videos/") || path.startsWith("/clip/")
            host.contains("reddit") -> path.contains("/comments/")
            else -> false
        }
    }

    /** Known video sites: always show the Download button there,
     *  even on feed pages whose URL is not a single-video URL. */
    fun isKnownVideoHost(url: String): Boolean {
        val host = runCatching { java.net.URI(url).host ?: "" }
            .getOrDefault("").lowercase()
        return listOf(
            "youtube", "youtu.be", "tiktok", "instagram", "facebook",
            "fb.watch", "x.com", "twitter", "vimeo", "soundcloud",
            "dailymotion", "twitch", "reddit"
        ).any { host.contains(it) }
    }

    /** Short site label for a URL, e.g. "YouTube". */
    fun siteLabel(url: String): String {
        val host = runCatching { java.net.URI(url).host ?: "" }
            .getOrDefault("")
            .removePrefix("www.")
            .removePrefix("m.")
        return when {
            host.contains("youtube") || host == "youtu.be" -> "YouTube"
            host.contains("tiktok") -> "TikTok"
            host.contains("instagram") -> "Instagram"
            host.contains("facebook") || host == "fb.watch" -> "Facebook"
            host == "x.com" || host.contains("twitter") -> "X"
            host.contains("vimeo") -> "Vimeo"
            host.contains("soundcloud") -> "SoundCloud"
            host.isBlank() -> "Web"
            else -> host.substringBefore('.')
                .replaceFirstChar { it.uppercase() }
        }
    }
}

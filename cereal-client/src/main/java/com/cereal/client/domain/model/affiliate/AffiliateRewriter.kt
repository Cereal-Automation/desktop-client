package com.cereal.client.domain.model.affiliate

import com.cereal.client.domain.model.notification.DiscordEmbed
import com.cereal.client.domain.model.notification.DiscordNotificationData
import com.cereal.client.domain.model.notification.EmailNotificationData
import com.cereal.client.domain.model.notification.Notification
import com.cereal.client.domain.model.notification.TelegramNotificationData
import com.cereal.client.domain.model.notification.TelegramParseMode
import java.net.URI
import java.net.URLEncoder

/**
 * The **Affiliate rewrite**: turns links to covered merchants into **rewritten links** carrying Cereal's
 * **Affiliate tag**. Pure, no I/O, in the spirit of `NotificationResolver`. A `null` config (none cached, or
 * unparsable) and empty lists rewrite nothing. A link with a known affiliate param, or on a known click host,
 * is left untouched, so nothing is rewritten twice. Short links are never followed.
 */
object AffiliateRewriter {
    const val DISCLOSURE = "Cereal may earn a commission from links in this message."

    /**
     * [notification] with its link targets rewritten and the disclosure appended when at least one link
     * changed; otherwise [notification] itself. Discord, Telegram and email are rewritten; other channels pass through.
     */
    fun rewrite(
        notification: Notification,
        config: AffiliateConfig?,
        subId: String,
    ): Notification {
        if (config == null) return notification
        val links = LinkRewriter(config, subId)
        return try {
            when (notification) {
                is DiscordNotificationData -> notification.rewritten(links)
                is TelegramNotificationData -> notification.rewritten(links)
                is EmailNotificationData -> notification.rewritten(links)
                else -> notification
            }.takeIf { links.changed } ?: notification
        } catch (
            @Suppress("SwallowedException") e: IllegalArgumentException,
        ) {
            // A longer link or the disclosure pushed the payload past a channel limit: send it as the script did.
            notification
        }
    }

    /** [url] as a rewritten link, or [url] unchanged when it isn't a direct link to a covered merchant. */
    fun rewriteUrl(
        url: String,
        config: AffiliateConfig?,
        subId: String,
    ): String = config?.let { LinkRewriter(it, subId).url(url) } ?: url

    private fun DiscordNotificationData.rewritten(links: LinkRewriter): DiscordNotificationData {
        val embeds = embeds.map { it.rewritten(links) }
        val content = content?.let(links::text)
        return copy(
            embeds = embeds,
            content = if (links.changed) listOfNotNull(content, "-# $DISCLOSURE").joinToString("\n") else content,
        )
    }

    /** HTML: only `href` targets, italic disclosure. Plain: visible URLs. Markdown modes pass through. */
    private fun TelegramNotificationData.rewritten(links: LinkRewriter): TelegramNotificationData =
        when (parseMode) {
            TelegramParseMode.HTML -> copy(text = links.html(text) + "\n\n<i>$DISCLOSURE</i>")
            null -> copy(text = links.text(text) + "\n\n$DISCLOSURE")
            else -> this
        }

    private fun EmailNotificationData.rewritten(links: LinkRewriter): EmailNotificationData {
        val body = links.text(body)
        return copy(body = if (links.changed) "$body\n\n$DISCLOSURE" else body)
    }

    private fun DiscordEmbed.rewritten(links: LinkRewriter): DiscordEmbed =
        copy(
            url = url?.let(links::url),
            description = description?.let(links::text),
            author = author?.let { it.copy(url = it.url?.let(links::url)) },
            fields = fields?.map { it.copy(value = links.text(it.value)) },
        )
}

/** Rewrites links against one config and remembers whether any changed. */
private class LinkRewriter(
    private val config: AffiliateConfig,
    private val subId: String,
) {
    var changed = false
        private set

    /** Bare URLs and masked `[text](url)` targets in markdown [text]. */
    fun text(text: String): String = URL_IN_TEXT.replace(text) { url(it.value) }

    /** `href` targets in Telegram HTML [html]; link text and everything else stays as it is. */
    fun html(html: String): String =
        HREF.replace(html) { match ->
            val (prefix, quote, raw) = match.destructured
            val target = htmlUnescape(raw)
            val rewritten = url(target)
            if (rewritten == target) match.value else "$prefix$quote${htmlEscape(rewritten)}$quote"
        }

    fun url(url: String): String {
        val rewritten = rewrite(url) ?: return url
        changed = true
        return rewritten
    }

    private fun rewrite(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull()
        val host =
            uri
                ?.takeIf { it.scheme?.lowercase() in WEB_SCHEMES }
                ?.host
                ?.lowercase()
                ?.removeSuffix(".")
        if (uri == null || host == null || isTagged(uri, host)) return null
        val program = bestProgram(host, uri.rawPath.orEmpty()) ?: return null
        return program.template
            .replace(AffiliateProgram.URL_PLACEHOLDER, encode(url))
            .replace(AffiliateProgram.SUBID_PLACEHOLDER, encode(subId))
    }

    /** Already carries someone's affiliate tag, or sits on a network click host. */
    private fun isTagged(
        uri: URI,
        host: String,
    ): Boolean {
        val params =
            uri.rawQuery
                ?.split('&')
                ?.map { it.substringBefore('=').lowercase() }
                .orEmpty()
        return config.knownTags.clickHosts.any { host.isOnDomain(it) } ||
            config.knownTags.params.any { it.lowercase() in params }
    }

    /** The most specific match: longest domain, then longest path prefix. */
    private fun bestProgram(
        host: String,
        path: String,
    ): AffiliateProgram? =
        config.programs
            .flatMap { program ->
                program.domains
                    .filter { host.isOnDomain(it.domain) }
                    .mapNotNull { domain ->
                        val prefix =
                            if (domain.pathPrefixes.isEmpty()) "" else domain.pathPrefixes.filter(path::startsWith).maxByOrNull { it.length }
                        prefix?.let { Triple(program, domain.domain.length, it.length) }
                    }
            }.maxWithOrNull(compareBy({ it.second }, { it.third }))
            ?.first

    private fun String.isOnDomain(domain: String): Boolean {
        val d = domain.lowercase()
        return this == d || endsWith(".$d")
    }

    private fun htmlUnescape(value: String) =
        value
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&amp;", "&")

    private fun htmlEscape(value: String) =
        value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")

    private fun encode(value: String) = URLEncoder.encode(value, Charsets.UTF_8).replace("+", "%20")

    private companion object {
        val WEB_SCHEMES = setOf("http", "https")
        val HREF = Regex("""(href\s*=\s*)(["'])(.*?)\2""", RegexOption.IGNORE_CASE)

        // ponytail: stops at parentheses, so a URL with `(` in its path is cut short; balance parens if a merchant needs it.
        val URL_IN_TEXT = Regex("""https?://[^\s<>()\[\]"]+[^\s<>()\[\]".,;:!?*_~']""", RegexOption.IGNORE_CASE)
    }
}

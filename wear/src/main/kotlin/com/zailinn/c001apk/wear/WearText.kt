package com.zailinn.c001apk.wear

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val htmlTagPattern = Regex("<[^>]+>")
private val brPattern = Regex("(?i)<br\\s*/?>")
private val blockClosePattern = Regex("(?i)</(p|div|li|h[1-6])>")
private val multiNewlinePattern = Regex("\n{3,}")
private val entityPattern = Regex("&(#[0-9]+|#[xX][0-9a-fA-F]+|[a-zA-Z]+);")
private val markdownLinkPattern = Regex("\\[([^\\]]+)]\\((https?://[^)\\s]+)\\)")
private val markdownHeadingPattern = Regex("(?m)^#{1,6}\\s+")
private val markdownBoldPattern = Regex("\\*\\*(.+?)\\*\\*")
private val namedEntities = mapOf(
    "amp" to "&",
    "lt" to "<",
    "gt" to ">",
    "quot" to "\"",
    "apos" to "'",
    "nbsp" to " ",
    "hellip" to "…",
    "mdash" to "—",
)

fun decodeHtmlEntities(input: String): String {
    if (!input.contains('&')) return input
    return entityPattern.replace(input) { match ->
        val body = match.groupValues[1]
        when {
            body.startsWith("#x") || body.startsWith("#X") ->
                body.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
            body.startsWith("#") ->
                body.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) }
            else -> namedEntities[body.lowercase()]
        } ?: match.value
    }
}

/** Cleans Coolapk HTML + Markdown fragments into crisp watch-readable plain text. */
fun wearPlainText(raw: String): String {
    if (raw.isBlank()) return ""
    var s = raw
        .replace(brPattern, "\n")
        .replace(blockClosePattern, "\n")
        .replace(Regex("(?i)<img[^>]*alt=[\"']([^\"']+)[\"'][^>]*>")) { it.groupValues[1] }
        .replace(htmlTagPattern, "")
    s = decodeHtmlEntities(s)
    // Strip trailing truncated tag fragments if Coolapk returned a summary.
    val brokenTag = s.indexOf("<a ")
    if (brokenTag >= 0) s = s.substring(0, brokenTag)
    s = markdownLinkPattern.replace(s) { it.groupValues[1] }
    s = markdownHeadingPattern.replace(s, "")
    s = markdownBoldPattern.replace(s) { it.groupValues[1] }
    return s.replace(multiNewlinePattern, "\n\n").trim()
}

fun wearRelativeTime(seconds: Long?): String {
    if (seconds == null || seconds <= 0L) return ""
    val nowSec = System.currentTimeMillis() / 1000L
    val diff = (nowSec - seconds).coerceAtLeast(0L)
    return when {
        diff < 60 -> "刚刚"
        diff < 3600 -> "${diff / 60}分钟前"
        diff < 86400 -> "${diff / 3600}小时前"
        diff < 86400 * 7 -> "${diff / 86400}天前"
        else -> SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(seconds * 1000L))
    }
}

fun wearCountLabel(value: Int?): String {
    val n = value ?: 0
    return when {
        n <= 0 -> ""
        n >= 10000 -> String.format(Locale.getDefault(), "%.1fw", n / 10000f)
        n >= 1000 -> String.format(Locale.getDefault(), "%.1fk", n / 1000f)
        else -> n.toString()
    }
}

fun normalizeImageUrl(url: String?): String? {
    val raw = url?.trim().orEmpty()
    if (raw.isEmpty()) return null
    return when {
        raw.startsWith("//") -> "https:$raw"
        raw.startsWith("http://") -> "https://" + raw.removePrefix("http://")
        raw.startsWith("https://") -> raw
        else -> null
    }
}

fun extractCoolapkId(url: String?, prefix: String): String? {
    val raw = url?.trim().orEmpty()
    val idx = raw.indexOf(prefix)
    if (idx < 0) return null
    return raw.substring(idx + prefix.length).takeWhile { it.isDigit() }.takeIf { it.isNotEmpty() }
}

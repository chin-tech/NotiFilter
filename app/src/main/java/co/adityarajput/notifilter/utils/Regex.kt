package co.adityarajput.notifilter.utils

import co.adityarajput.notifilter.data.models.App
import co.adityarajput.notifilter.data.models.Notification
import net.fellbaum.jemoji.EmojiManager

const val EMOJI_PATTERN_DISPLAY = "\\p{Emoji}"
private const val EMOJI_PATTERN_INTERNAL = "\uE010"

private val TEMPLATE_PLACEHOLDER_REGEX = Regex("""\$\{([^}]+)\}""")

data class SingleRegexCaptures(
    val indexed: Map<Int, String>,
    val named: Map<String, String>,
)

data class RegexCaptures(
    val indexed: Map<Int, String> = emptyMap(),
    val named: Map<String, String> = emptyMap(),
    val titleIndexed: Map<Int, String> = emptyMap(),
    val titleNamed: Map<String, String> = emptyMap(),
    val contentIndexed: Map<Int, String> = emptyMap(),
    val contentNamed: Map<String, String> = emptyMap(),
)

private fun String.findMatchIn(input: String): MatchResult? {
    var pattern = this
    var text = input

    if (contains(EMOJI_PATTERN_DISPLAY)) {
        pattern = pattern.replace(EMOJI_PATTERN_DISPLAY, EMOJI_PATTERN_INTERNAL)
        text = EmojiManager.replaceAllEmojis(text, EMOJI_PATTERN_INTERNAL)
    }

    return Regex(pattern).find(text)
}

fun String.containsMatchIn(input: String): Boolean = findMatchIn(input) != null

fun String.extractMatchCapturesIn(input: String): SingleRegexCaptures? {
    val match = findMatchIn(input) ?: return null

    val indexed = match.groupValues.mapIndexed { index, value -> index to value }.toMap()
    val named = buildMap {
        val namedGroups = match.groups as? MatchNamedGroupCollection ?: return@buildMap
        for (name in extractNamedGroupNames(this@extractMatchCapturesIn)) {
            try {
                put(name, namedGroups[name]?.value ?: "")
            } catch (_: IllegalArgumentException) {
                // Ignore false positives if a pattern construct wasn't a real named group
            }
        }
    }

    return SingleRegexCaptures(indexed, named)
}

internal fun extractNamedGroupNames(pattern: String): List<String> {
    val names = mutableListOf<String>()
    var i = 0
    var inCharClass = false
    var inQuote = false

    while (i < pattern.length) {
        val c = pattern[i]

        if (inQuote) {
            if (c == '\\' && i + 1 < pattern.length && pattern[i + 1] == 'E') {
                inQuote = false
                i += 2
            } else {
                i++
            }
            continue
        }

        if (c == '\\') {
            if (i + 1 < pattern.length && pattern[i + 1] == 'Q') {
                inQuote = true
            }
            i += 2
            continue
        }

        if (inCharClass) {
            if (c == ']') inCharClass = false
            i++
            continue
        }

        if (c == '[') {
            inCharClass = true
            i++
            // A ']' immediately after '[' or '[^' is a literal char, not closing the class
            if (i < pattern.length && pattern[i] == '^') i++
            if (i < pattern.length && pattern[i] == ']') i++
            continue
        }

        if (c == '(' && i + 3 < pattern.length && pattern[i + 1] == '?' && pattern[i + 2] == '<') {
            val start = i + 3
            val first = pattern[start]
            if (first in 'a'..'z' || first in 'A'..'Z') {
                var end = start + 1
                while (end < pattern.length && (pattern[end] in 'a'..'z' || pattern[end] in 'A'..'Z' || pattern[end] in '0'..'9')) {
                    end++
                }
                if (end < pattern.length && pattern[end] == '>') {
                    names.add(pattern.substring(start, end))
                    i = end + 1
                    continue
                }
            }
        }

        i++
    }

    return names
}

fun String.replaceWithNotificationData(
    notification: Notification,
    allPackages: List<App>,
    captures: RegexCaptures = RegexCaptures(),
): String = TEMPLATE_PLACEHOLDER_REGEX.replace(this) { match ->
    val key = match.groupValues[1]
    val resolved: String? = when {
        key == "app" -> notification.appNameFrom(allPackages)
        key == "title" -> notification.title
        key == "content" -> notification.content
        key == "postTime" -> notification.timestamp.toReadableTime()
        key == "package" -> notification.origin
        key.startsWith("title.") -> {
            val subKey = key.removePrefix("title.")
            subKey.toIntOrNull()?.let { captures.titleIndexed[it] } ?: captures.titleNamed[subKey]
        }
        key.startsWith("content.") -> {
            val subKey = key.removePrefix("content.")
            subKey.toIntOrNull()?.let { captures.contentIndexed[it] } ?: captures.contentNamed[subKey]
        }
        else -> key.toIntOrNull()?.let { captures.indexed[it] } ?: captures.named[key]
    }
    resolved ?: match.value
}

fun String.isValidRegex() = try {
    this
        .replace(EMOJI_PATTERN_DISPLAY, EMOJI_PATTERN_INTERNAL)
        .run { Regex(this).pattern == this }
} catch (_: Exception) {
    false
}

private const val REGEX_META_CHARACTERS = "\\.^$|?*+()[]{}"

fun String.generateRegex() = buildString {
    append('^')
    for (char in this@generateRegex) {
        if (REGEX_META_CHARACTERS.contains(char))
            append('\\')
        append(char)
    }
    append('$')
}

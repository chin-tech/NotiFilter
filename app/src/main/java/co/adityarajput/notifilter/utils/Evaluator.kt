package co.adityarajput.notifilter.utils

import co.adityarajput.evaluator.Evaluator
import co.adityarajput.evaluator.Function
import co.adityarajput.notifilter.data.models.Notification

fun String.evaluateAgainst(notification: Notification?): Boolean =
    evaluateWithCaptures(notification).first

fun String.evaluateWithCaptures(notification: Notification?): Pair<Boolean, RegexCaptures> {
    val allIndexed = mutableMapOf<Int, String>()
    val allNamed = mutableMapOf<String, String>()
    val titleIndexed = mutableMapOf<Int, String>()
    val titleNamed = mutableMapOf<String, String>()
    val contentIndexed = mutableMapOf<Int, String>()
    val contentNamed = mutableMapOf<String, String>()

    fun recordMatch(
        captures: SingleRegexCaptures,
        targetIndexed: MutableMap<Int, String>,
        targetNamed: MutableMap<String, String>,
    ) {
        captures.indexed[0]?.let { fullMatch ->
            targetIndexed.putIfAbsent(0, fullMatch)
            allIndexed.putIfAbsent(0, fullMatch)
        }
        var nextTargetIndex = (targetIndexed.keys.maxOrNull() ?: 0) + 1
        var nextAllIndex = (allIndexed.keys.maxOrNull() ?: 0) + 1
        for (groupIndex in captures.indexed.keys.filter { it > 0 }.sorted()) {
            val value = captures.indexed.getValue(groupIndex)
            targetIndexed[nextTargetIndex++] = value
            allIndexed[nextAllIndex++] = value
        }
        targetNamed.putAll(captures.named)
        allNamed.putAll(captures.named)
    }

    val matched = Evaluator(
        object : Function("titleMatches", 1) {
            override fun evaluate(arguments: List<String>): String {
                val captures = arguments[0].extractMatchCapturesIn(notification?.title ?: "")
                if (captures != null) recordMatch(captures, titleIndexed, titleNamed)
                return (captures != null).toString()
            }
        },
        object : Function("contentMatches", 1) {
            override fun evaluate(arguments: List<String>): String {
                val captures = arguments[0].extractMatchCapturesIn(notification?.content ?: "")
                if (captures != null) recordMatch(captures, contentIndexed, contentNamed)
                return (captures != null).toString()
            }
        },
    ).evaluate(this).toBooleanStrict()

    return matched to RegexCaptures(
        indexed = allIndexed,
        named = allNamed,
        titleIndexed = titleIndexed,
        titleNamed = titleNamed,
        contentIndexed = contentIndexed,
        contentNamed = contentNamed,
    )
}

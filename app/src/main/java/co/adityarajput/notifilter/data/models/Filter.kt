package co.adityarajput.notifilter.data.models

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.PrimaryKey
import co.adityarajput.notifilter.utils.RegexCaptures
import co.adityarajput.notifilter.utils.containsMatchIn
import co.adityarajput.notifilter.utils.evaluateAgainst
import co.adityarajput.notifilter.utils.evaluateWithCaptures
import co.adityarajput.notifilter.utils.extractMatchCapturesIn
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "filters")
data class Filter(
    @Embedded(prefix = "app_")
    val app: App,

    // INFO: Can also hold an expression to be evaulated
    val regexPattern: String,

    val action: Action,

    val regexTarget: RegexTarget = RegexTarget.OR,

    val secondaryRegexPattern: String? = null,

    @Embedded(prefix = "schedule_")
    val schedule: Schedule = Schedule(),

    val enabled: Boolean = true,

    val historyEnabled: Boolean = true,

    @ColumnInfo(defaultValue = "0")
    val widgetEnabled: Boolean = false,

    @ColumnInfo(defaultValue = "0")
    val priority: Int = 0,

    @ColumnInfo(defaultValue = "NULL")
    val cooldown: Long? = null,

    val hits: Int = 0,

    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
) {
    init {
        if (regexTarget == RegexTarget.AND) {
            requireNotNull(secondaryRegexPattern) { "Secondary pattern must be provided for AND target" }
        }
    }

    val title
        get() = buildString {
            if (regexTarget == RegexTarget.EXPRESSION) {
                append("`${regexPattern}`")
            } else {
                append("/${regexPattern}/")

                if (regexTarget == RegexTarget.AND)
                    append(" && /${secondaryRegexPattern}/")
            }
        }

    fun matchesTextOf(notification: Notification): Boolean {
        return when (regexTarget) {
            RegexTarget.TITLE ->
                regexPattern.containsMatchIn(notification.title)

            RegexTarget.CONTENT ->
                regexPattern.containsMatchIn(notification.content)

            RegexTarget.OR ->
                regexPattern.containsMatchIn(notification.title) ||
                        regexPattern.containsMatchIn(notification.content)

            RegexTarget.AND ->
                regexPattern.containsMatchIn(notification.title) &&
                        secondaryRegexPattern!!.containsMatchIn(notification.content)

            RegexTarget.EXPRESSION ->
                regexPattern.evaluateAgainst(notification)
        }
    }

    fun extractCapturesFrom(notification: Notification): RegexCaptures {
        return when (regexTarget) {
            RegexTarget.TITLE -> {
                val match = regexPattern.extractMatchCapturesIn(notification.title)
                RegexCaptures(
                    indexed = match?.indexed ?: emptyMap(),
                    named = match?.named ?: emptyMap(),
                    titleIndexed = match?.indexed ?: emptyMap(),
                    titleNamed = match?.named ?: emptyMap(),
                )
            }

            RegexTarget.CONTENT -> {
                val match = regexPattern.extractMatchCapturesIn(notification.content)
                RegexCaptures(
                    indexed = match?.indexed ?: emptyMap(),
                    named = match?.named ?: emptyMap(),
                    contentIndexed = match?.indexed ?: emptyMap(),
                    contentNamed = match?.named ?: emptyMap(),
                )
            }

            RegexTarget.OR -> {
                val titleMatch = regexPattern.extractMatchCapturesIn(notification.title)
                val contentMatch = regexPattern.extractMatchCapturesIn(notification.content)
                val primaryMatch = titleMatch ?: contentMatch
                RegexCaptures(
                    indexed = primaryMatch?.indexed ?: emptyMap(),
                    named = (contentMatch?.named ?: emptyMap()) + (titleMatch?.named ?: emptyMap()),
                    titleIndexed = titleMatch?.indexed ?: emptyMap(),
                    titleNamed = titleMatch?.named ?: emptyMap(),
                    contentIndexed = contentMatch?.indexed ?: emptyMap(),
                    contentNamed = contentMatch?.named ?: emptyMap(),
                )
            }

            RegexTarget.AND -> {
                val titleMatch = regexPattern.extractMatchCapturesIn(notification.title)
                val contentMatch = secondaryRegexPattern!!.extractMatchCapturesIn(notification.content)
                val combinedIndexed = buildMap {
                    (titleMatch?.indexed?.get(0) ?: contentMatch?.indexed?.get(0))?.let {
                        put(0, it)
                    }
                    var nextIndex = 1
                    titleMatch?.indexed?.keys?.filter { it > 0 }?.sorted()?.forEach {
                        put(nextIndex++, titleMatch.indexed.getValue(it))
                    }
                    contentMatch?.indexed?.keys?.filter { it > 0 }?.sorted()?.forEach {
                        put(nextIndex++, contentMatch.indexed.getValue(it))
                    }
                }
                RegexCaptures(
                    indexed = combinedIndexed,
                    named = (titleMatch?.named ?: emptyMap()) + (contentMatch?.named ?: emptyMap()),
                    titleIndexed = titleMatch?.indexed ?: emptyMap(),
                    titleNamed = titleMatch?.named ?: emptyMap(),
                    contentIndexed = contentMatch?.indexed ?: emptyMap(),
                    contentNamed = contentMatch?.named ?: emptyMap(),
                )
            }

            RegexTarget.EXPRESSION ->
                regexPattern.evaluateWithCaptures(notification).second
        }
    }

    fun isNotOnCooldown(notifications: List<Notification>): Boolean {
        if (cooldown == null)
            return true

        val latestFilteredNotification =
            notifications.filter { it.filterId == id }.maxByOrNull { it.timestamp }

        if (latestFilteredNotification == null)
            return true

        return System.currentTimeMillis() - latestFilteredNotification.timestamp > cooldown
    }
}

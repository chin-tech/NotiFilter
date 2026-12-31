package co.adityarajput.notifilter.data.models

import android.app.Notification as AndroidNotification
import android.app.Person
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.os.BundleCompat
import androidx.room.*
import androidx.room.ForeignKey.Companion.SET_NULL
import kotlin.math.abs

@Entity(
    "notifications",
    foreignKeys = [
        ForeignKey(
            Filter::class,
            ["id"],
            ["filterId"],
            SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["filterId"]),
    ],
)
data class Notification(
    val title: String,

    val content: String,

    val origin: String,

    val timestamp: Long,

    @ColumnInfo(defaultValue = "1")
    val showInHistory: Boolean = true,

    @ColumnInfo(defaultValue = "0")
    val showInWidget: Boolean = false,

    @ColumnInfo(defaultValue = "NULL")
    val filterId: Int? = null,

    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
) {
    constructor(sbn: StatusBarNotification, id: Int = 0) : this(
        extractTitleAndContent(sbn),
        sbn,
        id,
    )

    private constructor(
        titleAndContent: Pair<String, String>,
        sbn: StatusBarNotification,
        id: Int,
    ) : this(
        titleAndContent.first,
        titleAndContent.second,
        sbn.packageName,
        sbn.postTime,
        id = id,
    )

    val data get() = listOf(origin, title, content, timestamp, filterId)

    /**
     * Checks whether this notification is the same as another,
     * apart from a time delay (tolerating 10 seconds of further mismatch).
     */
    fun matches(other: Notification, delay: Long = 0) =
        this.origin == other.origin
                && this.title == other.title
                && this.content == other.content
                && abs(abs(this.timestamp - other.timestamp) - delay) < 10 * 1000L
                && this.filterId == other.filterId

    fun appNameFrom(packages: List<App>) =
        packages.find { it.packageName == origin }?.name ?: origin
}

private fun extractTitleAndContent(sbn: StatusBarNotification): Pair<String, String> {
    val extras = sbn.notification.extras
    val messagingStyle = runCatching {
        NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(sbn.notification)
    }.getOrNull()

    val rawMessages = runCatching {
        BundleCompat.getParcelableArray(extras, AndroidNotification.EXTRA_MESSAGES, Bundle::class.java)
            ?.filterIsInstance<Bundle>()
    }.getOrNull()

    val lastMessageText = messagingStyle?.messages
        ?.lastOrNull { !it.text.isNullOrBlank() }
        ?.text
        ?: rawMessages?.lastOrNull { !it.getCharSequence("text").isNullOrBlank() }
            ?.getCharSequence("text")

    val lastMessageSender = messagingStyle?.messages
        ?.lastOrNull { !it.person?.name.isNullOrBlank() }
        ?.person
        ?.name
        ?: rawMessages?.asReversed()?.firstNotNullOfOrNull { bundle ->
            runCatching {
                BundleCompat.getParcelable(bundle, "sender_person", Person::class.java)?.name
            }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: bundle.getCharSequence("sender")?.takeIf { it.isNotBlank() }
        }

    val title = resolveNotificationTitle(
        extraTitle = extras.getCharSequence(AndroidNotification.EXTRA_TITLE),
        conversationTitle = messagingStyle?.conversationTitle
            ?: extras.getCharSequence(AndroidNotification.EXTRA_CONVERSATION_TITLE),
        lastMessageSender = lastMessageSender,
    )

    val content = resolveNotificationContent(
        bigText = extras.getCharSequence(AndroidNotification.EXTRA_BIG_TEXT),
        lastMessageText = lastMessageText,
        text = extras.getCharSequence(AndroidNotification.EXTRA_TEXT),
        textLines = extras.getCharSequenceArray(AndroidNotification.EXTRA_TEXT_LINES),
    )

    return title to content
}

internal fun resolveNotificationTitle(
    extraTitle: CharSequence?,
    conversationTitle: CharSequence?,
    lastMessageSender: CharSequence?,
): String =
    extraTitle?.toString()?.takeIf { it.isNotBlank() }
        ?: conversationTitle?.toString()?.takeIf { it.isNotBlank() }
        ?: lastMessageSender?.toString()?.takeIf { it.isNotBlank() }
        ?: ""

internal fun resolveNotificationContent(
    bigText: CharSequence?,
    lastMessageText: CharSequence?,
    text: CharSequence?,
    textLines: Array<CharSequence>?,
): String =
    bigText?.toString()?.takeIf { it.isNotBlank() }
        ?: lastMessageText?.toString()?.takeIf { it.isNotBlank() }
        ?: text?.toString()?.takeIf { it.isNotBlank() }
        ?: textLines
            ?.mapNotNull { it.toString().takeIf { line -> line.isNotBlank() } }
            ?.joinToString("\n")
            ?.takeIf { it.isNotBlank() }
        ?: ""

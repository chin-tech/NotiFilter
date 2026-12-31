package co.adityarajput.notifilter.data.models

import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationTest {
    @Test
    fun resolveNotificationTitle_prefersTitleThenConversationThenSender() {
        assertEquals(
            "Direct Title",
            resolveNotificationTitle("Direct Title", "Conv Title", "Sender"),
        )
        assertEquals(
            "Group Chat",
            resolveNotificationTitle(null, "Group Chat", "Sender"),
        )
        assertEquals(
            "Amazon",
            resolveNotificationTitle("   ", null, "Amazon"),
        )
        assertEquals(
            "",
            resolveNotificationTitle(null, "", " "),
        )
    }

    @Test
    fun resolveNotificationContent_supportsBigTextMessagingStyleTextAndInboxLines() {
        // BigTextStyle takes precedence over truncated android.text
        assertEquals(
            "Full big text with enter code 535958",
            resolveNotificationContent(
                bigText = "Full big text with enter code 535958",
                lastMessageText = null,
                text = "Truncated...",
                textLines = null,
            ),
        )

        // MessagingStyle (e.g. QUIK / QKSMS) where android.bigText and android.text are null/empty
        assertEquals(
            "You've got a package! enter code 535958",
            resolveNotificationContent(
                bigText = null,
                lastMessageText = "You've got a package! enter code 535958",
                text = null,
                textLines = null,
            ),
        )

        // MessagingStyle takes precedence over a generic summary in android.text
        assertEquals(
            "enter code 535958",
            resolveNotificationContent(
                bigText = null,
                lastMessageText = "enter code 535958",
                text = "2 new messages",
                textLines = null,
            ),
        )

        // Standard notification with android.text
        assertEquals(
            "Standard text",
            resolveNotificationContent(
                bigText = null,
                lastMessageText = null,
                text = "Standard text",
                textLines = null,
            ),
        )

        // InboxStyle fallback to android.textLines
        assertEquals(
            "Line 1\nLine 2",
            resolveNotificationContent(
                bigText = null,
                lastMessageText = null,
                text = "",
                textLines = arrayOf("Line 1", "   ", "Line 2"),
            ),
        )
    }
}

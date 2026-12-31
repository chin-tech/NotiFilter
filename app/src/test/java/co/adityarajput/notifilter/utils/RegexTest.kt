package co.adityarajput.notifilter.utils

import co.adityarajput.notifilter.data.models.App
import co.adityarajput.notifilter.data.models.Notification
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RegexTest {
    @Test
    fun Regex_containsMatchIn_normal() {
        assertTrue("sample".containsMatchIn("This is a sample string."))
        assertFalse("test".containsMatchIn("This is a sample string."))
        assertTrue("\\w{6}".containsMatchIn("This is a sample string."))
        assertFalse("\\w{7}".containsMatchIn("This is a sample string."))
    }

    @Test
    fun Regex_containsMatchIn_emoji() {
        assertTrue("🌍".containsMatchIn("Hello, 🌍"))
        assertFalse("👋".containsMatchIn("Hello, 🌍"))
        assertFalse("🌍".containsMatchIn("Hello, world"))

        assertTrue(EMOJI_PATTERN_DISPLAY.containsMatchIn("Hello, 🌍"))
        assertTrue("$EMOJI_PATTERN_DISPLAY, $EMOJI_PATTERN_DISPLAY".containsMatchIn("👋, 🌍"))
        assertFalse(EMOJI_PATTERN_DISPLAY.containsMatchIn("Hello, world"))
    }

    @Test
    fun Regex_replaceWithNotificationData() {
        val notification = Notification("MyTitle", "MyContent", "com.example.app", 0, id = 1)
        val allPackages = listOf(App("MyApp", "com.example.app"))

        assertEquals(
            $$"MyApp (com.example.app) sent MyTitle - MyContent and ${unknown}",
            $$"${app} (${package}) sent ${title} - ${content} and ${unknown}"
                .replaceWithNotificationData(notification, allPackages),
        )
    }

    @Test
    fun Regex_replaceWithNotificationData_captures() {
        val amazonContent =
            "You've got a package! Scan this barcode http://g-ecx.images-amazon.com/images/G/01/barcodes/blank003._SR4096,1024_ZXcc415a3533353935384c4b5dce,0,0,0,0,advc128d,30,0,0,0_AC_BO30,255,255,255_SCLZZZZZZZ_.jpg or enter code 535958 at the ESN Package Ctr Amazon Locker. Pick up by 01/03/2027.."
        val notification = Notification("Amazon", amazonContent, "com.google.android.apps.messaging", 0)
        val allPackages = listOf(App("Messages", "com.google.android.apps.messaging"))

        val numberedMatch = """enter code (\d+) at the (.+?) Amazon Locker\. Pick up by (\d+/\d+/\d+)"""
            .extractMatchCapturesIn(notification.content)!!
        val numberedCaptures = RegexCaptures(
            indexed = numberedMatch.indexed,
            named = numberedMatch.named,
            contentIndexed = numberedMatch.indexed,
            contentNamed = numberedMatch.named,
        )

        assertEquals(
            "Amazon Locker - 535958",
            $$"Amazon Locker - ${1}".replaceWithNotificationData(notification, allPackages, numberedCaptures),
        )
        assertEquals(
            "ESN Package Ctr (by 01/03/2027)",
            $$"${2} (by ${3})".replaceWithNotificationData(notification, allPackages, numberedCaptures),
        )
        assertEquals(
            $$"535958 | ${99}",
            $$"${content.1} | ${99}".replaceWithNotificationData(notification, allPackages, numberedCaptures),
        )

        val namedMatch = """enter code (?<code>\d+) at the (?<locker>.+?) Amazon Locker"""
            .extractMatchCapturesIn(notification.content)!!
        val namedCaptures = RegexCaptures(
            indexed = namedMatch.indexed,
            named = namedMatch.named,
            contentIndexed = namedMatch.indexed,
            contentNamed = namedMatch.named,
        )

        assertEquals(
            "Amazon Locker - 535958",
            $$"Amazon Locker - ${code}".replaceWithNotificationData(notification, allPackages, namedCaptures),
        )
        assertEquals(
            "ESN Package Ctr - 535958",
            $$"${content.locker} - ${content.code}".replaceWithNotificationData(
                notification,
                allPackages,
                namedCaptures,
            ),
        )
    }

    @Test
    fun Regex_replaceWithNotificationData_singlePassAndSpecialChars() {
        val notification = Notification($$"${content}", $$"Price is $50 \\ cash", "com.example.app", 0)
        val allPackages = listOf(App("Shop", "com.example.app"))
        val match = """Price is (\$\d+ \\ \w+)""".extractMatchCapturesIn(notification.content)!!
        val captures = RegexCaptures(indexed = match.indexed, named = match.named)

        // ${title} contains literal "${content}", which must NOT be expanded in a second pass,
        // and "$" / "\" inside captures must be preserved verbatim.
        assertEquals(
            $$"${content} => $50 \\ cash",
            $$"${title} => ${1}".replaceWithNotificationData(notification, allPackages, captures),
        )
    }

    @Test
    fun Regex_extractMatchCapturesIn_optionalAndLookbehindAndEscapes() {
        val optionalMatch = """(?<prefix>VIP )?code (?<code>\d+)""".extractMatchCapturesIn("code 1234")!!
        assertEquals("", optionalMatch.indexed[1])
        assertEquals("1234", optionalMatch.indexed[2])
        assertEquals("", optionalMatch.named["prefix"])
        assertEquals("1234", optionalMatch.named["code"])

        val lookbehindMatch = """(?<=code )(?<code>\d+)""".extractMatchCapturesIn("enter code 535958")!!
        assertEquals("535958", lookbehindMatch.indexed[0])
        assertEquals("535958", lookbehindMatch.named["code"])

        assertEquals(
            listOf("real"),
            extractNamedGroupNames("""\(?<escaped> [(?<inClass>a)] \Q(?<quoted>b)\E (?<=lb) (?<real>\d+)"""),
        )
    }

    @Test
    fun Regex_generateRegex() {
        assertEquals("^test$", "test".generateRegex())
        assertEquals(
            "^tom@newsletter\\.tomscott\\.com$",
            "tom@newsletter.tomscott.com".generateRegex(),
        )
        assertEquals("^assertTrue\\(0 == 0\\)$", "assertTrue(0 == 0)".generateRegex())
    }
}

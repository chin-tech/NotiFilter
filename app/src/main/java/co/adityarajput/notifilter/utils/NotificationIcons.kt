package co.adityarajput.notifilter.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.service.notification.StatusBarNotification
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.scale
import co.adityarajput.notifilter.R
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

const val SMALL_ICON_DEFAULT = "default"
const val SMALL_ICON_ORIGINAL = "original"

const val LARGE_ICON_NONE = "none"
const val LARGE_ICON_APP = "app"
const val LARGE_ICON_ORIGINAL = "original"

const val ICON_PRESET_PREFIX = "preset:"
const val ICON_CUSTOM_PREFIX = "custom:"

private const val CUSTOM_ICONS_DIR = "custom_icons"

enum class NotificationIconPreset(
    val key: String,
    @param:DrawableRes val drawableRes: Int,
    @param:StringRes val labelRes: Int,
) {
    PACKAGE("package", R.drawable.ic_notif_package, R.string.icon_preset_package),
    MESSAGE("message", R.drawable.ic_notif_message, R.string.icon_preset_message),
    MAIL("mail", R.drawable.ic_notif_mail, R.string.icon_preset_mail),
    BELL("bell", R.drawable.ic_notif_bell, R.string.icon_preset_bell),
    LOCK("lock", R.drawable.ic_notif_lock, R.string.icon_preset_lock),
    STAR("star", R.drawable.ic_notif_star, R.string.icon_preset_star),
    WARNING("warning", R.drawable.ic_notif_warning, R.string.icon_preset_warning),
    CART("cart", R.drawable.ic_notif_cart, R.string.icon_preset_cart);

    val token get() = "$ICON_PRESET_PREFIX$key"

    companion object {
        fun fromToken(token: String): NotificationIconPreset? =
            if (token.startsWith(ICON_PRESET_PREFIX)) {
                val key = token.removePrefix(ICON_PRESET_PREFIX)
                entries.find { it.key == key }
            } else null
    }
}

fun isCustomIconToken(token: String): Boolean = token.startsWith(ICON_CUSTOM_PREFIX)

fun saveCustomIcon(
    context: Context,
    uri: Uri,
    prefix: String,
    maxSizePx: Int,
): String? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxSizePx * 2 || bounds.outHeight / sampleSize > maxSizePx * 2) {
        sampleSize *= 2
    }

    val decoded = context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sampleSize })
    } ?: return null

    val largest = max(decoded.width, decoded.height)
    val finalBitmap = if (largest > maxSizePx) {
        val ratio = maxSizePx.toFloat() / largest.toFloat()
        val targetW = max(1, (decoded.width * ratio).roundToInt())
        val targetH = max(1, (decoded.height * ratio).roundToInt())
        decoded.scale(targetW, targetH)
    } else {
        decoded
    }

    val dir = File(context.filesDir, CUSTOM_ICONS_DIR).apply { mkdirs() }
    val fileName = "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(12)}.png"
    val outFile = File(dir, fileName)
    outFile.outputStream().use { out ->
        finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    if (finalBitmap !== decoded) decoded.recycle()
    finalBitmap.recycle()

    "$ICON_CUSTOM_PREFIX$fileName"
}.onFailure {
    Logger.e("NotificationIcons", "Failed to save custom icon", it)
}.getOrNull()

fun loadCustomIconBitmap(context: Context, token: String): Bitmap? {
    if (!token.startsWith(ICON_CUSTOM_PREFIX)) return null
    val fileName = token.removePrefix(ICON_CUSTOM_PREFIX)
    if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\')) return null

    return runCatching {
        val dir = File(context.filesDir, CUSTOM_ICONS_DIR).canonicalFile
        val file = File(dir, fileName).canonicalFile
        if (file.parentFile != dir || !file.exists()) return null
        BitmapFactory.decodeFile(file.absolutePath)
    }.onFailure {
        Logger.e("NotificationIcons", "Failed to load custom icon $token", it)
    }.getOrNull()
}

fun drawableToBitmap(drawable: Drawable, maxSizePx: Int = 192): Bitmap {
    val rawW = if (drawable.intrinsicWidth > 0) drawable.intrinsicWidth else maxSizePx
    val rawH = if (drawable.intrinsicHeight > 0) drawable.intrinsicHeight else maxSizePx
    val largest = max(rawW, rawH)
    val scale = if (largest > maxSizePx) maxSizePx.toFloat() / largest.toFloat() else 1f
    val width = max(1, (rawW * scale).roundToInt())
    val height = max(1, (rawH * scale).roundToInt())

    val bitmap = createBitmap(width, height)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, width, height)
    drawable.draw(canvas)
    return bitmap
}

fun loadAppLauncherIconBitmap(context: Context, packageName: String, maxSizePx: Int = 192): Bitmap? =
    runCatching {
        val drawable = context.packageManager.getApplicationIcon(packageName)
        drawableToBitmap(drawable, maxSizePx)
    }.getOrNull()

fun resolveSmallIcon(
    context: Context,
    sbn: StatusBarNotification,
    iconToken: String,
): IconCompat {
    val fallback = IconCompat.createWithResource(context, R.drawable.notifications_off)

    return when {
        iconToken == SMALL_ICON_DEFAULT -> fallback

        iconToken == SMALL_ICON_ORIGINAL -> {
            val originalBitmap = runCatching {
                sbn.notification.smallIcon?.loadDrawable(context)?.let { drawableToBitmap(it, 96) }
            }.getOrNull() ?: runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val appIcon = context.packageManager.getApplicationIcon(sbn.packageName)
                    (appIcon as? AdaptiveIconDrawable)?.monochrome?.let { drawableToBitmap(it, 96) }
                } else null
            }.getOrNull()

            originalBitmap?.let { IconCompat.createWithBitmap(it) } ?: fallback
        }

        iconToken.startsWith(ICON_PRESET_PREFIX) -> {
            val preset = NotificationIconPreset.fromToken(iconToken)
            if (preset != null) IconCompat.createWithResource(context, preset.drawableRes)
            else fallback
        }

        iconToken.startsWith(ICON_CUSTOM_PREFIX) -> {
            loadCustomIconBitmap(context, iconToken)
                ?.let { IconCompat.createWithBitmap(it) }
                ?: fallback
        }

        else -> fallback
    }
}

fun resolveLargeIcon(
    context: Context,
    sbn: StatusBarNotification,
    iconToken: String,
): Bitmap? = when {
    iconToken == LARGE_ICON_NONE -> null

    iconToken == LARGE_ICON_APP ->
        loadAppLauncherIconBitmap(context, sbn.packageName, 192)

    iconToken == LARGE_ICON_ORIGINAL ->
        runCatching {
            sbn.notification.getLargeIcon()?.loadDrawable(context)?.let { drawableToBitmap(it, 192) }
        }.getOrNull() ?: loadAppLauncherIconBitmap(context, sbn.packageName, 192)

    iconToken.startsWith(ICON_CUSTOM_PREFIX) ->
        loadCustomIconBitmap(context, iconToken)

    else -> null
}

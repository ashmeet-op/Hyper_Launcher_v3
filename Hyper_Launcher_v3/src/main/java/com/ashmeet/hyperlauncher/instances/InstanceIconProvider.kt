package com.ashmeet.hyperlauncher.instances

import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.Drawable
import androidx.annotation.NonNull
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.graphics.drawable.toDrawable
import net.ashmeet.hyperlauncher.R
import java.io.File

object InstanceIconProvider {
    const val FALLBACK_ICON_NAME = "default"
    private val sIconCache = HashMap<String, Drawable>()
    private val sStaticIconCache = HashMap<String, Drawable>()
    private val sStaticIcons = HashMap<String, Int>()
    private var sLastUiMode = -1

    init {
        sStaticIcons["default"] = R.drawable.ic_hyper_full
        sStaticIcons["fabric"] = R.drawable.ic_fabric
        sStaticIcons["quilt"] = R.drawable.ic_quilt
        sStaticIcons["forge"] = R.drawable.ic_forge
        sStaticIcons["neoforge"] = R.drawable.ic_neoforge
        sStaticIcons["optifine"] = R.drawable.img_loader_optifine
        sStaticIcons["vanilla"] = R.drawable.img_old_grass_block
        sStaticIcons["horizon"] = R.drawable.ic_horizon
        sStaticIcons["modrinth"] = R.drawable.ic_modrinth
        sStaticIcons["curseforge"] = R.drawable.ic_curseforge
        sStaticIcons["legacyfabric"] = R.drawable.img_loader_legacy_fabric
    }

    @JvmStatic
    fun fetchIcon(resources: Resources, instance: DisplayInstance): Drawable {
        checkUiMode(resources)

        val iconFile = instance.getInstanceIconLocation()
        if (iconFile.isFile && iconFile.canRead()) {
            val fileKey = "${iconFile.absolutePath}_${iconFile.lastModified()}"
            val cachedIcon = sIconCache[fileKey]
            if (cachedIcon != null) return cachedIcon

            val instanceIcon = fetchInstanceFileIcon(resources, fileKey, iconFile)
            if (instanceIcon != null) return instanceIcon
        }

        return fetchStaticIcon(resources, instance.icon)
    }

    @JvmStatic
    fun dropIcon(instance: DisplayInstance) {
        val file = instance.getInstanceIconLocation()
        val path = file.absolutePath
        sIconCache.keys.removeAll { it.startsWith(path) }
    }


    private fun checkUiMode(resources: Resources) {
        val currentUiMode = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (sLastUiMode != currentUiMode) {
            sStaticIconCache.clear()
            sIconCache.clear()
            sLastUiMode = currentUiMode
        }
    }

    private fun fetchInstanceFileIcon(resources: Resources, fileKey: String, iconLocation: File): Drawable? {
        val opts = BitmapFactory.Options()
        opts.inJustDecodeBounds = true
        BitmapFactory.decodeFile(iconLocation.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null

        opts.inSampleSize = calculateInSampleSize(opts)
        opts.inJustDecodeBounds = false
        opts.inPreferredConfig = Bitmap.Config.RGB_565

        val iconBitmap: Bitmap? = try {
            BitmapFactory.decodeFile(iconLocation.absolutePath, opts)
        } catch (_: OutOfMemoryError) {
            null
        }
        if (iconBitmap == null) return null
        val iconDrawable = iconBitmap.toDrawable(resources)
        sIconCache[fileKey] = iconDrawable
        return iconDrawable
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options): Int {
        val height = options.outHeight
        val width = options.outWidth
        var inSampleSize = 1

        if (height > 128 || width > 128) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= 128 || (halfWidth / inSampleSize) >= 128) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun fetchStaticIcon(resources: Resources, icon: String?): Drawable {
        val key = if (icon.isNullOrEmpty()) FALLBACK_ICON_NAME else icon
        var staticIcon = sStaticIconCache[key]
        if (staticIcon == null) {
            staticIcon = getStaticIcon(resources, key) ?: fetchFallbackIcon(resources)
            sStaticIconCache[key] = staticIcon
        }
        return staticIcon
    }

    @NonNull
    private fun fetchFallbackIcon(resources: Resources): Drawable {
        val cached = sStaticIconCache[FALLBACK_ICON_NAME]
        if (cached != null) return cached
        val fallbackIcon: Drawable = getStaticIcon(resources, FALLBACK_ICON_NAME)!!
        sStaticIconCache[FALLBACK_ICON_NAME] = fallbackIcon
        return fallbackIcon
    }

    private fun getStaticIcon(resources: Resources, icon: String): Drawable? {
        val staticIconResource = getStaticIconResource(icon)
        if (staticIconResource == -1) return null
        var drawable = ResourcesCompat.getDrawable(resources, staticIconResource, null)
        if (drawable != null && FALLBACK_ICON_NAME == icon) {
            val nightModeFlags = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            if (nightModeFlags != Configuration.UI_MODE_NIGHT_YES) {
                drawable = drawable.mutate()
                DrawableCompat.setTint(drawable, Color.BLACK)
            }
        }
        return drawable
    }

    @JvmStatic
    fun getStaticIconResource(icon: String?): Int {
        return sStaticIcons[icon] ?: -1
    }

    @JvmStatic
    fun hasStaticIcon(name: String?): Boolean {
        return sStaticIcons.containsKey(name)
    }
}

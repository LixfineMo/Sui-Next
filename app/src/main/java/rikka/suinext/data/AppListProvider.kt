package rikka.suinext.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable

object AppListProvider {

    fun load(context: Context): List<AppEntry> {
        val pm = context.packageManager
        return pm.getInstalledPackages(0).mapNotNull { info ->
            val app = info.applicationInfo ?: return@mapNotNull null
            AppEntry(
                uid = app.uid,
                label = app.loadLabel(pm).toString(),
                packageName = info.packageName,
                versionName = info.versionName ?: "",
                installTime = info.firstInstallTime,
                targetSdk = app.targetSdkVersion,
                isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                packageInfo = info,
            )
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    fun icon(context: Context, entry: AppEntry): Bitmap {
        val drawable: Drawable = entry.packageInfo.applicationInfo?.loadIcon(context.packageManager)
            ?: context.packageManager.defaultActivityIcon
        val size = 96
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bitmap
    }
}

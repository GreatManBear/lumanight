package com.lumanight.tv.edition

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** LumaNight and LumaNight Plus on one device would both draw a filter and change the sound, so everything counts twice. */
object OtherEdition {
    const val TITLE = "LumaNight is installed twice"
    const val TEXT = "LumaNight and LumaNight Plus both dim the screen and change the sound, so everything is applied twice. Keep only one."

    private const val BASE = "com.lumanight.tv"
    private const val PLUS = "com.lumanight.tv.plus"

    fun isInstalled(context: Context): Boolean =
        runCatching { context.packageManager.getPackageInfo(other(context), 0) }.isSuccess

    /** The system page where the other one can be stopped or uninstalled. */
    fun openInfo(context: Context) {
        val page = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", other(context), null))
        runCatching { context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun other(context: Context) = if (context.packageName == PLUS) BASE else PLUS
}

package com.adri.homelauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class PackageAddedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_PACKAGE_ADDED || intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
        val pkg = intent.data?.schemeSpecificPart ?: return
        val p = context.getSharedPreferences("home", Context.MODE_PRIVATE)
        val pending = p.getStringSet("pending_new_apps", emptySet())?.toMutableSet() ?: mutableSetOf()
        pending.add(pkg)
        p.edit().putStringSet("pending_new_apps", pending).apply()
    }
}

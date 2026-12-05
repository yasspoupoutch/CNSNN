package com.poupoutch.cnsnn.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.poupoutch.cnsnn.Cloud
import com.poupoutch.cnsnn.core.CloudRepair
import com.poupoutch.cnsnn.core.CloudRepairState

/**
 * Repairs a phone left stuck after the 1.6 crash loop (see core CloudRepair): server failures while
 * Internet works are counted on the phone, and after a few in a row Firebase's local copy is wiped at
 * the next launch. Nothing is shown to the player and the account stays the same.
 */
object CloudHealth {
    private fun prefs(context: Context) = context.getSharedPreferences("cnsnn.cloud", Context.MODE_PRIVATE)

    private fun load(context: Context): CloudRepairState = prefs(context).run {
        CloudRepairState(getInt("failures", 0), getBoolean("pending", false), getLong("lastRepair", 0L))
    }

    private fun save(context: Context, state: CloudRepairState) {
        prefs(context).edit().putInt("failures", state.failures).putBoolean("pending", state.pending)
            .putLong("lastRepair", state.lastRepairMs).apply()
    }

    /** Internet really works (Android checked it), not just a network without access. */
    private fun online(context: Context): Boolean = runCatching {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(false)

    private val reported = mutableSetOf<String>()

    /** A call to the server failed (not a full quota, not a refusal the app expects). */
    @Synchronized fun failed(context: Context, error: Throwable? = null) {
        val before = load(context)
        val isOnline = online(context)
        // Online failures go to Crashlytics as non-fatal reports (once per kind of error and launch), so a phone
        // stuck without its rankings tells us why. No pseudo, no e-mail: only the error.
        if (isOnline && error != null && reported.add(error.javaClass.name + ":" + (error as? com.google.firebase.firestore.FirebaseFirestoreException)?.code)) {
            runCatching { com.google.firebase.crashlytics.FirebaseCrashlytics.getInstance().recordException(error) }
        }
        val after = CloudRepair.failed(before, isOnline, System.currentTimeMillis())
        if (after == before) return
        save(context, after)
        // A sign-in that the server no longer accepts gets a fresh one at once.
        if (after.pending && !before.pending) runCatching { Cloud.auth.currentUser?.getIdToken(true) }
    }

    /** A read from the server worked. */
    @Synchronized fun succeeded(context: Context) {
        val before = load(context)
        val after = CloudRepair.succeeded(before)
        if (after != before) save(context, after)
    }

    /** Application.onCreate, before anything uses Firestore: wipes its local copy if a repair waits. */
    fun repairAtLaunch(context: Context) {
        val (run, after) = CloudRepair.launch(load(context), System.currentTimeMillis())
        if (!run) return
        save(context, after)
        // Allowed only before Firestore starts, which is the case this early. The server's data, the
        // account and the progress the app keeps itself are not touched.
        runCatching { Cloud.db.clearPersistence() }
    }
}

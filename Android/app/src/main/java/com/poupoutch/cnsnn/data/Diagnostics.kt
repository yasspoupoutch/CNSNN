package com.poupoutch.cnsnn.data

import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.firestore.FirebaseFirestoreException

/**
 * Every server failure the app meets goes to Crashlytics as a non-fatal report whose stack starts at the place it
 * happened, so each origin is its own issue in the console (Yasin, 5 Dec 2026: "pour que si qqn a un problème on
 * sache d'où ça vient"). Once per place and kind of error per launch, without pseudo or e-mail: only the error.
 * Expected answers (a taken pseudo, no network) are not reported. Same rules as the iPhone (App/Services/Diagnostics.swift).
 */
object Diagnostics {
    class ServerFailure(message: String, cause: Throwable) : Exception(message, cause)

    private val reported = mutableSetOf<String>()
    private val internal = setOf(Diagnostics::class.java.name, CloudError::class.java.name, CloudError.Companion::class.java.name, CloudHealth::class.java.name)

    fun report(error: Throwable) {
        if (error is kotlinx.coroutines.CancellationException) return
        if (error is CloudError && error.kind != CloudError.Kind.OFFLINE && error.kind != CloudError.Kind.SERVER_FULL) return
        if (CloudError.code(error) == CloudError.Code.NETWORK) return
        val stack = Throwable().stackTrace.dropWhile { it.className in internal || it.methodName == "note" }
        val place = stack.firstOrNull()?.let { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" } ?: "?"
        val kind = error.javaClass.simpleName + ((error as? FirebaseFirestoreException)?.code?.let { " $it" } ?: "")
        val isNew = synchronized(reported) { reported.add("$place|$kind") }
        if (!isNew) return
        runCatching {
            FirebaseCrashlytics.getInstance().recordException(ServerFailure("$kind à $place", error).apply { stackTrace = stack.toTypedArray() })
        }
    }
}

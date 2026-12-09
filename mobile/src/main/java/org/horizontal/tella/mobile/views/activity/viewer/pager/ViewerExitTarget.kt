package org.horizontal.tella.mobile.views.activity.viewer.pager

import android.graphics.Rect
import java.lang.ref.WeakReference
import java.util.UUID

fun interface ViewerExitTarget {
    fun exitBoundsOnScreen(fileId: String): Rect?
}

object ViewerExitTargets {
    private val targets = mutableMapOf<String, WeakReference<ViewerExitTarget>>()

    fun register(target: ViewerExitTarget): String {
        targets.values.removeAll { it.get() == null }
        val token = UUID.randomUUID().toString()
        targets[token] = WeakReference(target)
        return token
    }

    fun find(token: String?): ViewerExitTarget? = token?.let { targets[it]?.get() }

    fun unregister(token: String?) {
        token?.let { targets.remove(it) }
    }
}

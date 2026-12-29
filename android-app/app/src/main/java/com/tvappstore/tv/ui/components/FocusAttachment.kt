package com.tvappstore.tv.ui.components

import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import java.util.IdentityHashMap

/**
 * Tracks which FocusRequesters currently have a live focus target in the composition.
 *
 * Compose throws IllegalStateException("FocusRequester is not initialized") when a
 * focusProperties direction resolves to a requester whose node left the tree, e.g.
 * a hero banner recycled by the home LazyColumn, a shelf card scrolled off screen,
 * or the search text field after navigation. Reference shared requesters through
 * [orDefault] inside focusProperties so such stale directions fall back to Compose's
 * geometric search instead of crashing.
 */
object FocusAttachment {
    private val counts = IdentityHashMap<FocusRequester, Int>()

    fun attach(requester: FocusRequester) {
        synchronized(counts) {
            counts[requester] = (counts[requester] ?: 0) + 1
        }
    }

    fun detach(requester: FocusRequester) {
        synchronized(counts) {
            val current = counts[requester] ?: return
            if (current <= 1) counts.remove(requester) else counts[requester] = current - 1
        }
    }

    fun isAttached(requester: FocusRequester): Boolean =
        synchronized(counts) { (counts[requester] ?: 0) > 0 }

    /** Safe target for focusProperties: falls back to default geometric focus search. */
    fun orDefault(requester: FocusRequester?): FocusRequester =
        if (requester != null && isAttached(requester)) requester else FocusRequester.Default
}

/**
 * Applies focusRequester and tracks the requester's lifetime. Reference-counted so a
 * requester moving between sibling nodes (selected tab / category pill) never looks
 * detached during the removal of the old node.
 */
fun Modifier.trackedFocusRequester(requester: FocusRequester): Modifier = composed {
    DisposableEffect(requester) {
        FocusAttachment.attach(requester)
        onDispose { FocusAttachment.detach(requester) }
    }
    this.focusRequester(requester)
}

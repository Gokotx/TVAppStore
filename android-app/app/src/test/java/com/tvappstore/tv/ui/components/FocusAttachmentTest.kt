package com.tvappstore.tv.ui.components

import androidx.compose.ui.focus.FocusRequester
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FocusAttachmentTest {
    @Test
    fun unattachedRequesterFallsBackToDefaultSearch() {
        val requester = FocusRequester()
        assertSame(FocusRequester.Default, FocusAttachment.orDefault(requester))
        assertSame(FocusRequester.Default, FocusAttachment.orDefault(null))
    }

    @Test
    fun attachedRequesterIsUsedAndReferenceCounted() {
        val requester = FocusRequester()
        FocusAttachment.attach(requester)
        FocusAttachment.attach(requester)
        assertSame(requester, FocusAttachment.orDefault(requester))

        FocusAttachment.detach(requester)
        assertSame(requester, FocusAttachment.orDefault(requester))

        FocusAttachment.detach(requester)
        assertSame(FocusRequester.Default, FocusAttachment.orDefault(requester))
        assertEquals(false, FocusAttachment.isAttached(requester))
    }

    @Test
    fun detachingUnknownRequesterIsHarmless() {
        val requester = FocusRequester()
        FocusAttachment.detach(requester)
        assertSame(FocusRequester.Default, FocusAttachment.orDefault(requester))
    }
}

package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import org.junit.Test;
import static org.junit.Assert.*;

public class HomePageRequestsTest {
    @Test public void exhaustedCursorIsNotOfferedAgainUnlessItFailed() {
        HomePageRequests pages=new HomePageRequests();
        Object row=new Object();
        assertTrue(pages.available(row,"one"));
        assertTrue(pages.reserve(row,"one"));
        assertFalse(pages.available(row,"one"));
        assertTrue(pages.available(row,"two"));
        assertTrue(pages.retry(pages.generation(),row,"one"));
        assertTrue(pages.available(row,"one"));
    }

    @Test public void librarySelectionAndDownShareOneRequestUntilFailureOrAdvance() {
        HomePageRequests pages=new HomePageRequests();
        Object row=new Object();
        long generation=pages.generation();
        assertTrue(pages.reserve(row,"first"));  // Selection prefetch
        assertFalse(pages.reserve(row,"first")); // Down before the response
        assertTrue(pages.retry(generation,row,"first"));
        assertTrue(pages.reserve(row,"first"));
        assertFalse(pages.reserve(row,"first"));
        assertTrue(pages.reserve(row,"second"));
        assertFalse(pages.reserve(row,"first"));
    }

    @Test public void staleCompletionCannotReleaseNewerReservation() {
        HomePageRequests pages=new HomePageRequests();
        Object row=new Object();
        for (int i=0;i<1000;i++) {
            long old=pages.generation();
            pages.clear();
            assertFalse(pages.current(old));
            assertTrue(pages.current(pages.generation()));
            assertTrue(pages.reserve(row,"token"));
            assertFalse(pages.retry(old,row,"token"));
            assertFalse(pages.reserve(row,"token"));
        }
    }

    @Test public void onlyFailedPagesInTheCurrentFeedCanRetryOnNavigation() {
        HomePageRequests pages=new HomePageRequests();
        Object row=new String("shelf"), replacement=new String("shelf");
        assertTrue(pages.reserve(row,"a"));
        assertFalse(pages.retryable(row,"a"));
        assertTrue(pages.retry(pages.generation(),row,"a"));
        assertTrue(pages.retryable(row,"a"));
        assertFalse(pages.retryable(replacement,"a"));
        assertFalse(pages.retryable(row,"b"));
        assertTrue(pages.reserve(row,"a"));
        assertFalse(pages.retryable(row,"a"));
        assertFalse(pages.reserve(row,"a"));
        assertTrue(pages.retry(pages.generation(),row,"a"));
        pages.clear();
        assertFalse(pages.retryable(row,"a"));
    }

    @Test public void continuingAMutableRowUsesEachTokenOnlyOnce() {
        HomePageRequests pages=new HomePageRequests();
        Object row=new Object();
        assertFalse(pages.reserve(row,null));
        assertFalse(pages.reserve(row,""));
        assertTrue(pages.reserve(row,"first"));
        assertFalse(pages.reserve(row,"first"));
        assertTrue(pages.reserve(row,"second"));
        assertFalse(pages.reserve(row,"first"));
    }

    @Test public void failuresAndRefreshAllowRetryWithoutTouchingOtherRows() {
        HomePageRequests pages=new HomePageRequests();
        Object a=new String("duplicate title"), b=new String("duplicate title");
        assertTrue(pages.reserve(a,"same"));
        assertTrue(pages.reserve(b,"same"));
        assertTrue(pages.retry(pages.generation(),a,"same"));
        assertTrue(pages.reserve(a,"same"));
        assertFalse(pages.reserve(b,"same"));
        pages.clear();
        assertTrue(pages.reserve(b,"same"));
    }
}

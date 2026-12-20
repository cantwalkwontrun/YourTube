package com.liskovsoft.smartyoutubetv2.common.app.presenters;

import org.junit.Test;
import static org.junit.Assert.*;

public class ConnectionFailureTest {
    @Test public void wrappedDnsFailureNeverDisplaysHost() {
        String message=ConnectionFailure.message(new RuntimeException(new java.net.UnknownHostException("private.test")));
        assertTrue(message.contains("internet"));
        assertFalse(message.contains("private.test"));
    }
    @Test public void unrelatedErrorDoesNotClaimNetworkFailure() {
        assertEquals("Could not get a code. Please try again.", ConnectionFailure.message(new IllegalStateException("sensitive")));
    }
}

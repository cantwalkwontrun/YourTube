package com.liskovsoft.smartyoutubetv2.common.app.presenters.dialogs.menu;

import com.liskovsoft.mediaserviceinterfaces.MediaItemService;
import io.reactivex.disposables.Disposable;
import io.reactivex.subjects.PublishSubject;
import java.lang.reflect.Proxy;
import org.junit.Test;
import static org.junit.Assert.*;

public class VideoFeedbackTest {
    private final PublishSubject<Void> response = PublishSubject.create();
    private int requests, removals, failures;

    private Disposable submit(String token) {
        MediaItemService service = (MediaItemService) Proxy.newProxyInstance(
                MediaItemService.class.getClassLoader(), new Class<?>[]{MediaItemService.class},
                (proxy, method, args) -> {
                    requests++;
                    assertEquals("markAsNotInterestedObserve", method.getName());
                    assertEquals("reason", args[0]);
                    return response;
                });
        return VideoMenuPresenter.submitFeedbackReason(service, token, () -> removals++, () -> failures++);
    }

    @Test public void waitForConfirmationBeforeRemovingCard() {
        submit("reason");
        assertEquals(1, requests);
        assertEquals(0, removals);
        response.onComplete();
        assertEquals(1, removals);
        assertEquals(0, failures);
    }

    @Test public void failedFollowUpKeepsCardAndReportsFailure() {
        submit("reason");
        response.onError(new IllegalStateException("rejected"));
        assertEquals(0, removals);
        assertEquals(1, failures);
    }

    @Test public void missingReasonTokenDoesNotSubmitOrRemove() {
        submit(null);
        submit(" ");
        assertEquals(0, requests);
        assertEquals(0, removals);
        assertEquals(2, failures);
    }

    @Test public void cancelledFollowUpDoesNotModifyTheMenu() {
        submit("reason").dispose();
        response.onComplete();
        assertEquals(0, removals);
        assertEquals(0, failures);
    }
}

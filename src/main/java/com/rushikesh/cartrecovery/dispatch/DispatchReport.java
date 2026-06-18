package com.rushikesh.cartrecovery.dispatch;

import com.rushikesh.cartrecovery.scheduling.NotificationJob;
import java.util.List;

/**
 * Outcome of one dispatch tick: which due jobs were fired, suppressed (canceled), or failed to
 * publish (and therefore remain scheduled for retry). Used by the fake-clock verifier to assert
 * what would happen.
 */
public record DispatchReport(
        List<NotificationJob> fired,
        List<NotificationJob> canceled,
        List<NotificationJob> failed) {

    public DispatchReport {
        fired = List.copyOf(fired);
        canceled = List.copyOf(canceled);
        failed = List.copyOf(failed);
    }

    public int totalProcessed() {
        return fired.size() + canceled.size() + failed.size();
    }
}

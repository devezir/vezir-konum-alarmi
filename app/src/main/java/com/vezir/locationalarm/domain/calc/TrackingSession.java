package com.vezir.locationalarm.domain.calc;

import java.util.ArrayList;
import java.util.List;

/**
 * Coklu hedef eszamanli tetiklemede tek anda tek calan alarm + FIFO kuyruk yonetimi.
 */
public final class TrackingSession {

    public static final long DRILL_TARGET_ID = -999L;

    public static final class QueuedAlarm {
        public final long targetId;
        public final String title;
        public final String reason;
        public final boolean isDrill;
        public final long enqueuedAtMs;

        public QueuedAlarm(long targetId, String title, String reason, boolean isDrill, long enqueuedAtMs) {
            this.targetId = targetId;
            this.title = title != null ? title : "";
            this.reason = reason != null ? reason : "";
            this.isDrill = isDrill;
            this.enqueuedAtMs = enqueuedAtMs;
        }
    }

    private final List<QueuedAlarm> queue = new ArrayList<QueuedAlarm>();
    private int totalHandledInWave;

    public synchronized boolean enqueueTrigger(QueuedAlarm alarm) {
        if (alarm == null) {
            return false;
        }
        for (int i = 0; i < queue.size(); i++) {
            if (queue.get(i).targetId == alarm.targetId) {
                return false; // Zaten kuyrukta
            }
        }
        if (queue.isEmpty()) {
            totalHandledInWave = 0;
        }
        queue.add(alarm);
        return true;
    }

    public synchronized QueuedAlarm getCurrent() {
        return queue.isEmpty() ? null : queue.get(0);
    }

    public synchronized int getQueueSize() {
        return queue.size();
    }

    public synchronized int getCurrentDisplayIndex() {
        return queue.isEmpty() ? 0 : (totalHandledInWave + 1);
    }

    public synchronized int getTotalInCurrentWave() {
        return queue.isEmpty() ? 0 : (totalHandledInWave + queue.size());
    }

    public synchronized QueuedAlarm popCurrent() {
        if (queue.isEmpty()) {
            return null;
        }
        QueuedAlarm removed = queue.remove(0);
        if (queue.isEmpty()) {
            totalHandledInWave = 0;
        } else {
            totalHandledInWave++;
        }
        return removed;
    }

    public synchronized void removeTarget(long targetId) {
        for (int i = queue.size() - 1; i >= 0; i--) {
            if (queue.get(i).targetId == targetId) {
                queue.remove(i);
            }
        }
        if (queue.isEmpty()) {
            totalHandledInWave = 0;
        }
    }

    public synchronized void clear() {
        queue.clear();
        totalHandledInWave = 0;
    }
}

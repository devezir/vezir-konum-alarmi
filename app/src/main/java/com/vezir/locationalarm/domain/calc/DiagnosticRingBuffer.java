package com.vezir.locationalarm.domain.calc;

import com.vezir.locationalarm.domain.model.DiagnosticEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * Yalnizca mevcut oturum icin bellekte son N (varsayilan 50) tanilama olayini tutar.
 */
public final class DiagnosticRingBuffer {

    public static final int DEFAULT_CAPACITY = 50;

    private final int capacity;
    private final DiagnosticEvent[] buffer;
    private int head;
    private int size;

    public DiagnosticRingBuffer() {
        this(DEFAULT_CAPACITY);
    }

    public DiagnosticRingBuffer(int capacity) {
        this.capacity = Math.max(10, capacity);
        this.buffer = new DiagnosticEvent[this.capacity];
    }

    public synchronized void record(long timestampMs, long targetId, String tag, String detail) {
        buffer[head] = new DiagnosticEvent(timestampMs, targetId, tag, detail);
        head = (head + 1) % capacity;
        if (size < capacity) {
            size++;
        }
    }

    public synchronized List<DiagnosticEvent> snapshot() {
        List<DiagnosticEvent> out = new ArrayList<DiagnosticEvent>(size);
        int start = (head - size + capacity) % capacity;
        for (int i = 0; i < size; i++) {
            out.add(buffer[(start + i) % capacity]);
        }
        return out;
    }

    public synchronized void clear() {
        for (int i = 0; i < capacity; i++) {
            buffer[i] = null;
        }
        head = 0;
        size = 0;
    }

    public synchronized int size() {
        return size;
    }
}

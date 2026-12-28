package com.vezir.locationalarm.domain.model;

public final class DiagnosticEvent {
    public final long timestampMs;
    public final long targetId;
    public final String tag;
    public final String detail;

    public DiagnosticEvent(long timestampMs, long targetId, String tag, String detail) {
        this.timestampMs = timestampMs;
        this.targetId = targetId;
        this.tag = tag != null ? tag : "";
        this.detail = detail != null ? detail : "";
    }
}

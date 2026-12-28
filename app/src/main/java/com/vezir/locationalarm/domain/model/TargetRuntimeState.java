package com.vezir.locationalarm.domain.model;

public enum TargetRuntimeState {
    DISARMED,
    ARMED_OUTSIDE,
    ARMED_INSIDE,
    EXIT_LOCKED,
    CONFIRMING_ENTER,
    CONFIRMING_EXIT,
    PRE_ALERTED,
    TRIGGERED,
    SNOOZED,
    COOLDOWN_REARM
}

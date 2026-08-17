package com.example.incidentworkflow.domain;

public enum Urgency {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL;

    public boolean requiresEmergencyNotification() {
        return this == HIGH || this == CRITICAL;
    }
}

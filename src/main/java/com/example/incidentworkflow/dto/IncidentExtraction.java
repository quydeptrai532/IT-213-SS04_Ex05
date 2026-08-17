package com.example.incidentworkflow.dto;

import com.example.incidentworkflow.domain.Urgency;

import java.time.LocalDateTime;

public record IncidentExtraction(
        String orderCode,
        String licensePlate,
        Urgency urgency,
        String description,
        LocalDateTime incidentTime
) {
}

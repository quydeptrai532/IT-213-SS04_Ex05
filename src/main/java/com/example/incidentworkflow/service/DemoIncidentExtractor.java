package com.example.incidentworkflow.service;

import com.example.incidentworkflow.domain.Urgency;
import com.example.incidentworkflow.dto.IncidentExtraction;
import com.example.incidentworkflow.exception.IncidentValidationException;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;

@Component
public class DemoIncidentExtractor implements IncidentExtractor {

    @Override
    public IncidentExtraction extract(String rawMessage) {
        if (rawMessage == null || rawMessage.isBlank()) {
            throw new IncidentValidationException("rawMessage must not be blank");
        }

        Map<String, String> values = new HashMap<>();
        for (String part : rawMessage.split(";")) {
            String[] pair = part.trim().split("=", 2);
            if (pair.length == 2) {
                values.put(pair[0].trim(), pair[1].trim());
            }
        }

        try {
            return new IncidentExtraction(
                    values.get("orderCode"),
                    values.get("licensePlate"),
                    Urgency.valueOf(values.getOrDefault("urgency", "").toUpperCase()),
                    values.get("description"),
                    LocalDateTime.parse(values.getOrDefault("incidentTime", LocalDateTime.now().toString()))
            );
        } catch (IllegalArgumentException | DateTimeParseException ex) {
            throw new IncidentValidationException("Cannot extract a valid incident from raw message: " + ex.getMessage());
        }
    }
}

package com.example.incidentworkflow.service;

import com.example.incidentworkflow.dto.IncidentExtraction;

public interface IncidentExtractor {
    IncidentExtraction extract(String rawMessage);
}

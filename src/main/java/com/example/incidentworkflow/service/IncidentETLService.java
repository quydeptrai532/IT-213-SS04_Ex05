package com.example.incidentworkflow.service;

import com.example.incidentworkflow.domain.IncidentReport;
import com.example.incidentworkflow.domain.NotificationStatus;
import com.example.incidentworkflow.dto.IncidentExtraction;
import com.example.incidentworkflow.exception.IncidentValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

@Service
public class IncidentETLService {

    private static final Logger log = LoggerFactory.getLogger(IncidentETLService.class);
    private static final Pattern LICENSE_PLATE_PATTERN =
            Pattern.compile("^[0-9]{2}[A-Z]{1,2}-?[0-9]{3,5}(?:\\.[0-9]{2})?$");

    private final IncidentExtractor extractor;
    private final IncidentPersistenceService persistenceService;
    private final ConsoleAlertService consoleAlertService;

    public IncidentETLService(IncidentExtractor extractor,
                              IncidentPersistenceService persistenceService,
                              ConsoleAlertService consoleAlertService) {
        this.extractor = extractor;
        this.persistenceService = persistenceService;
        this.consoleAlertService = consoleAlertService;
    }

    public IncidentReport processReport(String rawMessage) {
        log.info("ETL_RECEIVED rawMessage={}", rawMessage);

        IncidentExtraction dto = extractor.extract(rawMessage);
        validate(dto);
        log.info("ETL_EXTRACTED orderCode={} plate={} urgency={}",
                dto.orderCode(), dto.licensePlate(), dto.urgency());

        // Transaction phase 1: the incident is committed independently first.
        IncidentReport saved = persistenceService.savePhase1(dto);

        if (!saved.getUrgency().requiresEmergencyNotification()) {
            log.info("ALERT_NOT_REQUIRED incidentId={} urgency={}", saved.getId(), saved.getUrgency());
            return saved;
        }

        // Alert delivery is deliberately outside the DB transaction.
        try {
            consoleAlertService.sendEmergencyAlert(saved);
            log.info("ALERT_DELIVERED incidentId={}", saved.getId());
            return persistenceService.updateNotificationStatusPhase2(
                    saved.getId(), NotificationStatus.SUCCESS);
        } catch (Exception alertException) {
            // Do not rethrow: phase 1 must remain committed even when notification fails.
            log.error("ALERT_FAILED incidentId={} orderCode={} plate={} error={}",
                    saved.getId(), saved.getOrderCode(), saved.getLicensePlate(),
                    alertException.getMessage(), alertException);

            return persistenceService.updateNotificationStatusPhase2(
                    saved.getId(), NotificationStatus.FAILED);
        }
    }

    private void validate(IncidentExtraction dto) {
        if (dto == null) {
            throw new IncidentValidationException("Extraction result must not be null");
        }
        if (dto.orderCode() == null || dto.orderCode().isBlank()) {
            throw new IncidentValidationException("orderCode is required");
        }
        if (dto.licensePlate() == null || dto.licensePlate().isBlank()) {
            throw new IncidentValidationException("licensePlate is required");
        }
        String normalizedPlate = dto.licensePlate().trim().toUpperCase();
        if (!LICENSE_PLATE_PATTERN.matcher(normalizedPlate).matches()) {
            throw new IncidentValidationException("Invalid license plate: " + dto.licensePlate());
        }
        if (dto.urgency() == null) {
            throw new IncidentValidationException("urgency is required");
        }
        if (dto.description() == null || dto.description().isBlank()) {
            throw new IncidentValidationException("description is required");
        }
        if (dto.incidentTime() == null) {
            throw new IncidentValidationException("incidentTime is required");
        }
    }
}

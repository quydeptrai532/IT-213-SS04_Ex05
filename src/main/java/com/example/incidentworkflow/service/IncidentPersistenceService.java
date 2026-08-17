package com.example.incidentworkflow.service;

import com.example.incidentworkflow.domain.IncidentReport;
import com.example.incidentworkflow.domain.NotificationStatus;
import com.example.incidentworkflow.dto.IncidentExtraction;
import com.example.incidentworkflow.repository.IncidentReportRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IncidentPersistenceService {

    private static final Logger log = LoggerFactory.getLogger(IncidentPersistenceService.class);

    private final IncidentReportRepository repository;

    public IncidentPersistenceService(IncidentReportRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public IncidentReport savePhase1(IncidentExtraction dto) {
        NotificationStatus initialStatus = dto.urgency().requiresEmergencyNotification()
                ? NotificationStatus.PENDING
                : NotificationStatus.NOT_REQUIRED;

        IncidentReport entity = new IncidentReport(
                dto.orderCode().trim(),
                dto.licensePlate().trim().toUpperCase(),
                dto.urgency(),
                dto.description().trim(),
                dto.incidentTime(),
                initialStatus
        );

        IncidentReport saved = repository.saveAndFlush(entity);
        log.info("PHASE_1_COMMITTED incidentId={} urgency={} notificationStatus={}",
                saved.getId(), saved.getUrgency(), saved.getNotificationStatus());
        return saved;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public IncidentReport updateNotificationStatusPhase2(Long incidentId, NotificationStatus status) {
        IncidentReport entity = repository.findById(incidentId)
                .orElseThrow(() -> new IllegalStateException("Incident not found: " + incidentId));

        entity.changeNotificationStatus(status);
        IncidentReport saved = repository.saveAndFlush(entity);
        log.info("PHASE_2_COMMITTED incidentId={} notificationStatus={}", incidentId, status);
        return saved;
    }
}

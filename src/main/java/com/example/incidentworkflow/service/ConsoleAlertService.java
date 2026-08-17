package com.example.incidentworkflow.service;

import com.example.incidentworkflow.domain.IncidentReport;
import com.example.incidentworkflow.exception.AlertDeliveryException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ConsoleAlertService {

    private static final Logger log = LoggerFactory.getLogger(ConsoleAlertService.class);
    private static final String FAILURE_MARKER = "[SIMULATE_ALERT_FAILURE]";

    public void sendEmergencyAlert(IncidentReport report) {
        if (report.getDescription() != null && report.getDescription().contains(FAILURE_MARKER)) {
            throw new AlertDeliveryException("Simulated console alert device busy");
        }

        log.warn("\n" +
                "+==============================================================+\n" +
                "|                 !!! RED EMERGENCY ALERT !!!                  |\n" +
                "+==============================================================+\n" +
                "| Incident ID : {}\n" +
                "| Order Code  : {}\n" +
                "| Plate       : {}\n" +
                "| Urgency     : {}\n" +
                "| Time        : {}\n" +
                "| Description : {}\n" +
                "+==============================================================+",
                report.getId(),
                report.getOrderCode(),
                report.getLicensePlate(),
                report.getUrgency(),
                report.getIncidentTime(),
                report.getDescription());
    }
}

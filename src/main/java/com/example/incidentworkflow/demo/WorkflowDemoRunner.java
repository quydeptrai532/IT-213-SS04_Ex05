package com.example.incidentworkflow.demo;

import com.example.incidentworkflow.domain.IncidentReport;
import com.example.incidentworkflow.repository.IncidentReportRepository;
import com.example.incidentworkflow.service.IncidentETLService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class WorkflowDemoRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(WorkflowDemoRunner.class);

    private final IncidentETLService etlService;
    private final IncidentReportRepository repository;

    public WorkflowDemoRunner(IncidentETLService etlService,
                              IncidentReportRepository repository) {
        this.etlService = etlService;
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        log.info("================ CASE 1: ALERT SUCCESS ================");
        IncidentReport success = etlService.processReport(
                "orderCode=ORD-2026-0001;" +
                "licensePlate=30A-12345;" +
                "urgency=HIGH;" +
                "description=Truck collision near warehouse gate;" +
                "incidentTime=2026-08-18T03:40:00");

        IncidentReport successFromDb = repository.findById(success.getId()).orElseThrow();
        log.info("DB_VERIFY incidentId={} exists=true notificationStatus={}",
                successFromDb.getId(), successFromDb.getNotificationStatus());

        log.info("================ CASE 2: ALERT FAILURE ================");
        IncidentReport failed = etlService.processReport(
                "orderCode=ORD-2026-0002;" +
                "licensePlate=51C-67890;" +
                "urgency=CRITICAL;" +
                "description=Vehicle fire [SIMULATE_ALERT_FAILURE];" +
                "incidentTime=2026-08-18T03:45:00");

        IncidentReport failedFromDb = repository.findById(failed.getId()).orElseThrow();
        log.info("DB_VERIFY incidentId={} exists=true notificationStatus={}",
                failedFromDb.getId(), failedFromDb.getNotificationStatus());

        log.info("WORKFLOW_DEMO_FINISHED totalRows={}", repository.count());
    }
}

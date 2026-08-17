package com.example.incidentworkflow.repository;

import com.example.incidentworkflow.domain.IncidentReport;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IncidentReportRepository extends JpaRepository<IncidentReport, Long> {
}

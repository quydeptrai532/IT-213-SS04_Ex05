package com.example.incidentworkflow.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "incident_reports")
public class IncidentReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_code", nullable = false, length = 50)
    private String orderCode;

    @Column(name = "license_plate", nullable = false, length = 20)
    private String licensePlate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Urgency urgency;

    @Column(nullable = false, length = 1000)
    private String description;

    @Column(name = "incident_time", nullable = false)
    private LocalDateTime incidentTime;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_status", nullable = false, length = 20)
    private NotificationStatus notificationStatus;

    protected IncidentReport() {
        // Required by JPA/Hibernate.
    }

    public IncidentReport(String orderCode,
                          String licensePlate,
                          Urgency urgency,
                          String description,
                          LocalDateTime incidentTime,
                          NotificationStatus notificationStatus) {
        this.orderCode = orderCode;
        this.licensePlate = licensePlate;
        this.urgency = urgency;
        this.description = description;
        this.incidentTime = incidentTime;
        this.notificationStatus = notificationStatus;
    }

    public Long getId() { return id; }
    public String getOrderCode() { return orderCode; }
    public String getLicensePlate() { return licensePlate; }
    public Urgency getUrgency() { return urgency; }
    public String getDescription() { return description; }
    public LocalDateTime getIncidentTime() { return incidentTime; }
    public NotificationStatus getNotificationStatus() { return notificationStatus; }

    public void changeNotificationStatus(NotificationStatus notificationStatus) {
        if (notificationStatus == null) {
            throw new IllegalArgumentException("notificationStatus must not be null");
        }
        this.notificationStatus = notificationStatus;
    }
}

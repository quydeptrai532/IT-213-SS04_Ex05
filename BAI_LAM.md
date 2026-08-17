# Bài 5: Thiết kế và hiện thực hóa Workflow sự cố khẩn cấp

## 1. Giải pháp thiết kế

Hệ thống được thiết kế theo nguyên tắc **fault isolation**: việc lưu sự cố và việc gửi cảnh báo không nằm trong cùng một transaction lớn. Mục tiêu là bảo đảm lỗi của thiết bị/kênh cảnh báo không được phép làm rollback dữ liệu sự cố đã được tiếp nhận hợp lệ.

Workflow chia thành hai pha transaction độc lập:

- **Phase 1 – Save Incident:** Sau khi ETL bóc tách và validate dữ liệu, hệ thống lưu `IncidentReport` bằng transaction `REQUIRES_NEW`. Nếu urgency là `HIGH` hoặc `CRITICAL`, trạng thái ban đầu là `PENDING`; nếu không cần cảnh báo thì là `NOT_REQUIRED`. Transaction này commit trước khi gửi cảnh báo.
- **Alert Delivery:** `ConsoleAlertService` chạy sau Phase 1 và nằm ngoài transaction lưu sự cố. Nếu phát cảnh báo thành công, workflow chuyển sang Phase 2 với trạng thái `SUCCESS`. Nếu service ném exception, `IncidentETLService` bắt exception, ghi log đầy đủ và vẫn tiếp tục Phase 2 để cập nhật `FAILED`.
- **Phase 2 – Update Notification Status:** Một transaction `REQUIRES_NEW` khác cập nhật riêng trường `notificationStatus`. Vì Phase 1 đã commit nên lỗi của alert không thể xóa bản ghi sự cố đã lưu.

Thiết kế này tốt hơn việc bọc toàn bộ workflow trong một `@Transactional` duy nhất. Nếu một transaction bao quanh cả lưu DB và gửi cảnh báo, việc ném RuntimeException trong lúc gửi alert có thể đánh dấu transaction rollback và làm mất bản ghi sự cố, trái với yêu cầu nghiệp vụ.

## 2. ASCII Flow Diagram

```text
+-------------------------+
| Raw Driver Message      |
+------------+------------+
             |
             v
+-------------------------+
| IncidentETLService      |
| Extract + Validate      |
+------------+------------+
             |
             v
+----------------------------------------+
| SAVE DB - PHASE 1                     |
| REQUIRES_NEW transaction              |
|                                        |
| HIGH / CRITICAL -> PENDING             |
| LOW / MEDIUM   -> NOT_REQUIRED         |
+-------------------+--------------------+
                    |
                    | COMMIT
                    v
          +--------------------+
          | Check Urgency      |
          +---------+----------+
                    |
          +---------+----------+
          |                    |
     LOW/MEDIUM          HIGH/CRITICAL
          |                    |
          v                    v
+-------------------+   +-------------------------+
| Return Incident   |   | ConsoleAlertService     |
| NOT_REQUIRED      |   | Send RED ALERT to log  |
+-------------------+   +------------+------------+
                                    |
                         +----------+----------+
                         |                     |
                      SUCCESS                ERROR
                         |                     |
                         v                     v
               +----------------+     +---------------------+
               | Status SUCCESS |     | catch Exception     |
               +-------+--------+     | log error + context |
                       |              +----------+----------+
                       |                         |
                       +------------+------------+
                                    |
                                    v
                     +----------------------------------+
                     | UPDATE DB - PHASE 2              |
                     | REQUIRES_NEW transaction         |
                     | SUCCESS or FAILED                |
                     +----------------+-----------------+
                                      |
                                      v
                            +------------------+
                            | Final DB record  |
                            +------------------+
```

## 3. Trạng thái thông báo

```java
public enum NotificationStatus {
    PENDING,
    SUCCESS,
    FAILED,
    NOT_REQUIRED
}
```

Ý nghĩa:

- `PENDING`: sự cố HIGH/CRITICAL đã được lưu nhưng alert chưa có kết quả cuối cùng.
- `SUCCESS`: cảnh báo đã được phát thành công.
- `FAILED`: alert gặp lỗi nhưng sự cố vẫn tồn tại trong DB.
- `NOT_REQUIRED`: urgency không thuộc HIGH/CRITICAL nên không cần cảnh báo đỏ.

## 4. IncidentReport Entity

```java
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

    protected IncidentReport() {}

    // constructor/getters omitted here; full source is in the project.
}
```

Entity sử dụng `EnumType.STRING` để DB lưu giá trị trạng thái có ý nghĩa thay vì ordinal. Điều này tránh lỗi khi thứ tự phần tử enum thay đổi.

## 5. ConsoleAlertService

```java
@Service
public class ConsoleAlertService {

    private static final Logger log = LoggerFactory.getLogger(ConsoleAlertService.class);

    public void sendEmergencyAlert(IncidentReport report) {
        if (report.getDescription().contains("[SIMULATE_ALERT_FAILURE]")) {
            throw new AlertDeliveryException("Simulated console alert device busy");
        }

        log.warn("!!! RED EMERGENCY ALERT !!! incidentId={} orderCode={} plate={} urgency={}",
                report.getId(), report.getOrderCode(),
                report.getLicensePlate(), report.getUrgency());
    }
}
```

Trong project, service in một khung cảnh báo nhiều dòng bằng SLF4J. Chuỗi `[SIMULATE_ALERT_FAILURE]` chỉ phục vụ kiểm thử fault tolerance.

## 6. IncidentETLService

```java
@Service
public class IncidentETLService {

    private final IncidentExtractor extractor;
    private final IncidentPersistenceService persistenceService;
    private final ConsoleAlertService consoleAlertService;

    public IncidentReport processReport(String rawMessage) {
        IncidentExtraction dto = extractor.extract(rawMessage);
        validate(dto);

        // Phase 1 is committed before alert delivery.
        IncidentReport saved = persistenceService.savePhase1(dto);

        if (!saved.getUrgency().requiresEmergencyNotification()) {
            return saved;
        }

        try {
            consoleAlertService.sendEmergencyAlert(saved);
            return persistenceService.updateNotificationStatusPhase2(
                    saved.getId(), NotificationStatus.SUCCESS);
        } catch (Exception ex) {
            log.error("ALERT_FAILED incidentId={} orderCode={} plate={} error={}",
                    saved.getId(), saved.getOrderCode(), saved.getLicensePlate(),
                    ex.getMessage(), ex);

            return persistenceService.updateNotificationStatusPhase2(
                    saved.getId(), NotificationStatus.FAILED);
        }
    }
}
```

Điểm quan trọng là `processReport()` cố ý **không bọc toàn bộ workflow trong một `@Transactional` duy nhất**. Hai thao tác DB được chuyển sang `IncidentPersistenceService` và mỗi thao tác sử dụng `REQUIRES_NEW`.

## 7. Transaction Isolation và Fault Tolerance

### Phase 1

```java
@Transactional(propagation = Propagation.REQUIRES_NEW)
public IncidentReport savePhase1(IncidentExtraction dto) {
    ...
    return repository.saveAndFlush(entity);
}
```

`saveAndFlush()` giúp lỗi constraint DB xuất hiện ngay trong transaction này. Khi method kết thúc thành công, transaction commit độc lập.

### Alert isolation

```java
try {
    consoleAlertService.sendEmergencyAlert(saved);
    ... SUCCESS ...
} catch (Exception alertException) {
    log.error(..., alertException);
    ... FAILED ...
}
```

Exception của alert bị cô lập trong `try-catch`. Không rethrow exception này lên transaction Phase 1 vì Phase 1 đã commit.

### Phase 2

```java
@Transactional(propagation = Propagation.REQUIRES_NEW)
public IncidentReport updateNotificationStatusPhase2(
        Long incidentId,
        NotificationStatus status) {
    ...
}
```

Phase 2 chỉ chịu trách nhiệm cập nhật kết quả phát thông báo. Nếu alert fail thì hệ thống ghi `FAILED`, giúp nhân viên kỹ thuật truy vấn và xử lý thủ công.

## 8. Tại sao phải chia hai pha thay vì một transaction?

Một transaction lớn tạo coupling giữa hai tài nguyên có đặc tính khác nhau:

1. Database là tài nguyên transactional và có khả năng rollback.
2. Console/thiết bị notification là side effect bên ngoài DB và không có rollback tương đương.

Nếu gửi cảnh báo thất bại và exception làm rollback toàn transaction, hệ thống sẽ mất cả bằng chứng rằng tài xế đã báo sự cố. Đây là lỗi nghiêm trọng hơn việc notification thất bại.

Với thiết kế hai pha, dữ liệu sự cố là **source of truth** được ưu tiên giữ lại. Notification trở thành thao tác best-effort có trạng thái theo dõi riêng. Đây chính là fault isolation: lỗi của một subsystem không lan truyền phá hỏng subsystem lưu trữ nghiệp vụ chính.

## 9. Minh chứng log – Case 1: phát cảnh báo thành công

```text
================ CASE 1: ALERT SUCCESS ================
ETL_RECEIVED rawMessage=orderCode=ORD-2026-0001;licensePlate=30A-12345;urgency=HIGH;...
ETL_EXTRACTED orderCode=ORD-2026-0001 plate=30A-12345 urgency=HIGH
PHASE_1_COMMITTED incidentId=1 urgency=HIGH notificationStatus=PENDING
+==============================================================+
|                 !!! RED EMERGENCY ALERT !!!                  |
+==============================================================+
| Incident ID : 1
| Order Code  : ORD-2026-0001
| Plate       : 30A-12345
| Urgency     : HIGH
+==============================================================+
ALERT_DELIVERED incidentId=1
PHASE_2_COMMITTED incidentId=1 notificationStatus=SUCCESS
DB_VERIFY incidentId=1 exists=true notificationStatus=SUCCESS
```

Kết quả: bản ghi được lưu ở Phase 1 với `PENDING`, alert thành công và Phase 2 chuyển trạng thái thành `SUCCESS`.

## 10. Minh chứng log – Case 2: alert thất bại nhưng DB vẫn lưu

```text
================ CASE 2: ALERT FAILURE ================
ETL_RECEIVED rawMessage=orderCode=ORD-2026-0002;licensePlate=51C-67890;urgency=CRITICAL;...
ETL_EXTRACTED orderCode=ORD-2026-0002 plate=51C-67890 urgency=CRITICAL
PHASE_1_COMMITTED incidentId=2 urgency=CRITICAL notificationStatus=PENDING
ALERT_FAILED incidentId=2 orderCode=ORD-2026-0002 plate=51C-67890 error=Simulated console alert device busy
com.example.incidentworkflow.exception.AlertDeliveryException: Simulated console alert device busy
PHASE_2_COMMITTED incidentId=2 notificationStatus=FAILED
DB_VERIFY incidentId=2 exists=true notificationStatus=FAILED
WORKFLOW_DEMO_FINISHED totalRows=2
```

Điểm cần chứng minh là dòng `PHASE_1_COMMITTED` xuất hiện **trước** lỗi alert và sau lỗi vẫn có:

```text
DB_VERIFY incidentId=2 exists=true notificationStatus=FAILED
```

Do đó lỗi cảnh báo không rollback bản ghi sự cố.

## 11. Cấu trúc project

```text
src/main/java/com/example/incidentworkflow/
├── IncidentWorkflowApplication.java
├── demo/
│   └── WorkflowDemoRunner.java
├── domain/
│   ├── IncidentReport.java
│   ├── NotificationStatus.java
│   └── Urgency.java
├── dto/
│   └── IncidentExtraction.java
├── exception/
│   ├── AlertDeliveryException.java
│   └── IncidentValidationException.java
├── repository/
│   └── IncidentReportRepository.java
└── service/
    ├── ConsoleAlertService.java
    ├── DemoIncidentExtractor.java
    ├── IncidentETLService.java
    ├── IncidentExtractor.java
    └── IncidentPersistenceService.java
```

## 12. GitHub Repository

```text
[ĐIỀN LINK GITHUB REPOSITORY SAU KHI PUSH PROJECT]
```

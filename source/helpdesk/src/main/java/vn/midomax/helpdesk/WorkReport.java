package vn.midomax.helpdesk;

import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;
import java.time.LocalDateTime;

/**
 * DynamicUpdate: chỉ ghi các cột thật sự đổi. Request giữ bản nạp từ đầu, nên ghi cả dòng sẽ đè tên dự án / sprint mà
 * người khác vừa đổi bằng câu UPDATE thẳng (renameProject, setSprint).
 */
@Entity
@DynamicUpdate
@Table(name = "work_reports")
public class WorkReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String projectName; // Tên dự án / hạng mục lớn

    @Column(nullable = false)
    private String taskTitle; // Tên công việc / tính năng chi tiết

    @Column(nullable = false)
    private String assignee; // Username của IT/Dev

    @Column(nullable = false)
    private String createdBy; // Username của người tạo báo cáo

    private String watchers; // Danh sách username người theo dõi (cách nhau bởi dấu phẩy)

    @Column(nullable = false)
    private String status; // PLANNING, PROGRESS, COMPLETED

    @Column(nullable = false)
    private Integer progressPercentage = 0; // 0 to 100

    private LocalDateTime startDate;

    private LocalDateTime dueDate;

    @Column(columnDefinition = "TEXT")
    private String dailyReport; // Ghi chú báo cáo tiến độ gần nhất / nhật ký làm việc

    private String priority; // URGENT, HIGH, NORMAL, LOW

    private String estimatedTime; // VD: "4 giờ", "2 ngày"

    private Double loggedHours = 0.0; // Tổng số giờ đã làm

    private String tags; // Danh sách thẻ nhãn (VD: "Backend,Urgent")

    private Boolean isTimerRunning = false; // Trạng thái bộ đếm giờ

    private LocalDateTime timerStartedAt; // Thời điểm bắt đầu đếm giờ

    @Column(name = "parent_id")
    private Long parentId; // ID của công việc cha (nếu là việc con / sub-task)

    @Column(name = "completed_at")
    private LocalDateTime completedAt; // Thời điểm thực sự đạt 100% / COMPLETED, dùng để chấm SLA

    @Column(name = "owner_confirmed", nullable = false)
    private Boolean ownerConfirmed = false; // Người tạo báo cáo đã chốt hoàn thành hay chưa

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public static final String ACCEPT_PENDING = "PENDING", ACCEPT_ACCEPTED = "ACCEPTED", ACCEPT_DECLINED = "DECLINED";

    /** Người được giao đã nhận việc chưa; null = không cần nhận (việc cũ, tự giao cho mình, nhập Excel). */
    @Column(name = "accept_status", length = 20)
    private String acceptStatus;

    @Column(name = "decline_reason", length = 500)
    private String declineReason;

    @Column(name = "assigned_by")
    private String assignedBy; // handle người giao gần nhất, để báo khi việc được nhận / bị từ chối

    /** Gọi mỗi khi việc được giao cho người mới: giao cho người khác thì phải chờ họ nhận. */
    public void assignedBy(String actor) {
        boolean self = assignee == null || assignee.isBlank() || assignee.trim().equalsIgnoreCase(actor);
        acceptStatus = self ? null : ACCEPT_PENDING;
        assignedBy = self ? null : actor;
        declineReason = null;
    }

    /** PENDING / DECLINED để hiện nhãn và nút; null khi không còn gì phải nhắc (đã nhận, không cần nhận, việc đã xong). */
    @jakarta.persistence.Transient
    public String getAcceptState() {
        return isDone() || ACCEPT_ACCEPTED.equals(acceptStatus) ? null : acceptStatus;
    }

    public String getAcceptStatus() { return acceptStatus; }
    public void setAcceptStatus(String acceptStatus) { this.acceptStatus = acceptStatus; }
    public String getDeclineReason() { return declineReason; }
    public void setDeclineReason(String declineReason) { this.declineReason = declineReason; }
    public String getAssignedBy() { return assignedBy; }

    /** Cột trên Bảng công việc (work_board_columns.id); null = cột đầu tiên có cùng trạng thái. */
    @Column(name = "board_column_id")
    private Long boardColumnId;

    /** Thứ tự thẻ trong cột trên Bảng (nhỏ ở trên); null = xếp theo ưu tiên / hạn chót như cũ. */
    @Column(name = "board_position")
    private Integer boardPosition;

    /** Sprint của việc cha (work_sprints.id); null = chưa xếp. Việc con ăn theo việc cha nên để trống. */
    @Column(name = "sprint_id")
    private Long sprintId;

    public Long getSprintId() { return sprintId; }
    public void setSprintId(Long sprintId) { this.sprintId = sprintId; }

    /** Việc "để sau": nằm ở tab Backlog, không lên Bảng / Danh sách / Dashboard / bộ đếm, chưa tính SLA. */
    public static final String STATUS_BACKLOG = "BACKLOG";

    @jakarta.persistence.Transient
    public boolean isBacklog() { return STATUS_BACKLOG.equalsIgnoreCase(status == null ? null : status.trim()); }

    public Long getBoardColumnId() { return boardColumnId; }
    public void setBoardColumnId(Long boardColumnId) { this.boardColumnId = boardColumnId; }
    public Integer getBoardPosition() { return boardPosition; }
    public void setBoardPosition(Integer boardPosition) { this.boardPosition = boardPosition; }

    /** Việc được xem là xong khi trạng thái COMPLETED hoặc tiến độ đạt 100%. */
    private boolean isDone() {
        return "COMPLETED".equals(status) || (progressPercentage != null && progressPercentage == 100);
    }

    /**
     * Đóng dấu mốc hoàn thành ngay khi việc đạt 100% và xoá mốc nếu bị mở lại.
     * Đặt ở lifecycle callback để mọi đường cập nhật (inline, modal, tự tính từ việc con)
     * đều được chấm mốc giống nhau.
     */
    private void stampCompletion() {
        if (isDone()) {
            if (completedAt == null) completedAt = LocalDateTime.now();
        } else {
            completedAt = null;
        }
    }

    public WorkReport() {
    }

    @PrePersist
    protected void onCreate() {
        dropSprintIfNotPlannable();
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
        if (progressPercentage == null) progressPercentage = 0;
        if (status == null || status.isEmpty()) status = "PLANNING";
        if (priority == null || priority.isEmpty()) priority = "NORMAL";
        if (loggedHours == null) loggedHours = 0.0;
        if (isTimerRunning == null) isTimerRunning = false;
        if (createdBy == null || createdBy.trim().isEmpty()) {
            createdBy = (assignee != null && !assignee.trim().isEmpty()) ? assignee.trim() : "system";
        }
        stampCompletion();
    }

    /** Trạng thái lúc nạp từ DB — để biết việc VỪA chuyển sang Hoàn thành ở lần lưu này. */
    @jakarta.persistence.Transient
    private String loadedStatus;

    @jakarta.persistence.PostLoad
    @jakarta.persistence.PostPersist
    protected void rememberLoadedStatus() {
        loadedStatus = status;
        loadedProjectKey = WorkProject.keyOf(projectName);
    }

    /** Khoá tên dự án lúc nạp từ DB — để biết việc VỪA chuyển sang dự án khác ở lần lưu này. */
    @jakarta.persistence.Transient
    private String loadedProjectKey;

    /** Sprint chỉ dành cho việc cha đã lên lịch: việc con ăn theo việc cha, việc Backlog là việc để sau. */
    private void dropSprintIfNotPlannable() {
        if (isBacklog() || (parentId != null && parentId > 0)) sprintId = null;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
        stampCompletion();
        // Sprint thuộc về một dự án: việc sang dự án khác bằng đường nào cũng rời sprint cũ.
        // Đổi TÊN dự án thì không qua đây (WorkReportRepository.renameProject là câu UPDATE thẳng) nên việc giữ sprint.
        String projectKey = WorkProject.keyOf(projectName);
        if (loadedProjectKey != null && !loadedProjectKey.equals(projectKey)) sprintId = null;
        loadedProjectKey = projectKey;
        // Rời Backlog cũng bỏ sprint: việc Backlog không có sprint, còn sót lại chỉ có thể do hai người lưu cùng lúc
        if (STATUS_BACKLOG.equalsIgnoreCase(loadedStatus) && !isBacklog()) sprintId = null;
        dropSprintIfNotPlannable();
        // Đổi trạng thái → bỏ cột cũ (cột chỉ có nghĩa với đúng trạng thái của nó): thẻ về cột đầu tiên của trạng thái mới,
        // nên việc đã đánh giá bị mở lại rồi hoàn thành lần nữa không tự quay lại ô đánh giá cũ.
        // Kéo thẻ trên Bảng thì /board/move đặt cột mới ngay sau khi đổi trạng thái.
        if (loadedStatus != null && (status == null || !loadedStatus.trim().equalsIgnoreCase(status.trim()))) {
            boardColumnId = null;
            boardPosition = null;
        }
        loadedStatus = status;
    }

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public String getProjectName() { return projectName; }
    public void setProjectName(String projectName) { this.projectName = projectName; }

    public String getTaskTitle() { return taskTitle; }
    public void setTaskTitle(String taskTitle) { this.taskTitle = taskTitle; }

    public String getAssignee() { return assignee; }
    public void setAssignee(String assignee) { this.assignee = assignee; }

    public String getWatchers() { return watchers; }

    /**
     * Giao diện cho gõ "@ten" để tag người theo dõi nên chuỗi gửi lên có thể lẫn ký tự @
     * và khoảng trắng thừa. Chuẩn hoá tại một chỗ để dữ liệu lưu luôn dạng "tin,trung".
     */
    public void setWatchers(String watchers) {
        if (watchers == null || watchers.isBlank()) {
            this.watchers = watchers;
            return;
        }
        java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
        for (String name : watchers.split(",")) {
            String clean = name.trim().replace("@", "");
            if (!clean.isEmpty()) names.add(clean);
        }
        this.watchers = String.join(",", names);
    }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Integer getProgressPercentage() { return progressPercentage; }
    public void setProgressPercentage(Integer progressPercentage) { this.progressPercentage = progressPercentage; }

    public LocalDateTime getStartDate() { return startDate; }
    public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }

    public LocalDateTime getDueDate() { return dueDate; }
    public void setDueDate(LocalDateTime dueDate) { this.dueDate = dueDate; }

    public String getDailyReport() { return dailyReport; }
    public void setDailyReport(String dailyReport) { this.dailyReport = dailyReport; }

    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }

    public String getEstimatedTime() { return estimatedTime; }
    public void setEstimatedTime(String estimatedTime) { this.estimatedTime = estimatedTime; }

    public Double getLoggedHours() { return loggedHours; }
    public void setLoggedHours(Double loggedHours) { this.loggedHours = loggedHours; }

    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }

    public Boolean getIsTimerRunning() { return isTimerRunning != null && isTimerRunning; }
    public void setIsTimerRunning(Boolean isTimerRunning) { this.isTimerRunning = isTimerRunning; }

    public LocalDateTime getTimerStartedAt() { return timerStartedAt; }
    public void setTimerStartedAt(LocalDateTime timerStartedAt) { this.timerStartedAt = timerStartedAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }

    public Boolean getOwnerConfirmed() { return Boolean.TRUE.equals(ownerConfirmed); }
    public void setOwnerConfirmed(Boolean ownerConfirmed) { this.ownerConfirmed = Boolean.TRUE.equals(ownerConfirmed); }

    /**
     * Việc cha đã gom đủ 100% từ các việc con nhưng còn chờ người tạo xác nhận —
     * lúc này thanh tổng bị giữ ở {@link #AWAITING_CONFIRM_PROGRESS}%.
     */
    @jakarta.persistence.Transient
    public boolean isAwaitingOwnerConfirm() {
        return !getOwnerConfirmed()
                && progressPercentage != null
                && progressPercentage == AWAITING_CONFIRM_PROGRESS
                && !"COMPLETED".equalsIgnoreCase(status);
    }

    /** Mức tiến độ tối đa của việc cha khi mọi việc con đã xong nhưng chủ báo cáo chưa chốt. */
    public static final int AWAITING_CONFIRM_PROGRESS = 90;

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    @Column(columnDefinition = "TEXT")
    private String delayReason; // Lý do giải trình khi hoàn thành trễ hạn (overdue)

    public String getDelayReason() { return delayReason; }
    public void setDelayReason(String delayReason) { this.delayReason = delayReason; }

    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }

    /**
     * Hạn chót của việc cha gần nhất, do service nạp vào khi đọc danh sách.
     * Không lưu DB — chỉ dùng để suy ra hạn hiệu lực của việc con.
     */
    @jakarta.persistence.Transient
    private LocalDateTime parentDueDate;

    public void setParentDueDate(LocalDateTime parentDueDate) { this.parentDueDate = parentDueDate; }
    public LocalDateTime getParentDueDate() { return parentDueDate; }

    /**
     * Hạn chấm SLA thực tế: việc con ăn theo deadline mà chủ công việc đặt ở việc cha,
     * không bị hạn riêng (thường chỉ là mốc nội bộ, chặt hơn) làm thành trễ hẹn oan.
     * Việc cha hoặc việc con không thuộc nhánh nào thì dùng hạn của chính nó.
     */
    @jakarta.persistence.Transient
    public LocalDateTime getEffectiveDueDate() {
        return parentDueDate != null ? parentDueDate : dueDate;
    }

    /**
     * Việc đã có hạn chót thì chỉ người tạo việc (hoặc Admin) được đổi — người được giao / người theo dõi
     * không tự dời hạn của mình. Việc chưa có hạn thì ai sửa được việc cũng đặt được.
     */
    public boolean deadlineLockedFor(String me, boolean admin) {
        boolean creator = me != null && createdBy != null && me.trim().equalsIgnoreCase(createdBy.trim());
        return getEffectiveDueDate() != null && !creator && !admin;
    }

    @jakarta.persistence.Transient
    public String getSlaStatus() {
        boolean done = isDone();
        LocalDateTime dueDate = getEffectiveDueDate();
        if (dueDate == null) {
            return done ? "Đúng hạn" : "Chưa kết thúc";
        }
        if (!done) {
            return LocalDateTime.now().isAfter(dueDate) ? "Quá hạn" : "Chưa kết thúc";
        }
        // Đã xong: chấm theo mốc hoàn thành thực tế, xong trước hạn thì luôn là đúng hạn
        // dù sau đó thời gian có trôi qua hạn chót.
        if (completedAt != null) {
            return completedAt.isAfter(dueDate) ? "Trễ hẹn" : "Đúng hạn";
        }
        // Dữ liệu cũ chưa có mốc hoàn thành: suy đoán theo giải trình trễ / thời điểm hiện tại.
        boolean hasDelayReason = delayReason != null && !delayReason.trim().isEmpty();
        return (hasDelayReason || LocalDateTime.now().isAfter(dueDate)) ? "Trễ hẹn" : "Đúng hạn";
    }

    @jakarta.persistence.Transient
    public String getSlaBadgeClass() {
        String sla = getSlaStatus();
        if ("Đúng hạn".equals(sla)) return "bg-success-subtle text-success border border-success-subtle";
        if ("Trễ hẹn".equals(sla)) return "bg-warning-subtle text-dark border border-warning";
        if ("Quá hạn".equals(sla)) return "bg-danger-subtle text-danger border border-danger-subtle";
        if ("Chưa kết thúc".equals(sla)) return "bg-info-subtle text-info border border-info-subtle";
        return "bg-light text-secondary border";
    }
}

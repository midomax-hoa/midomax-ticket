package vn.midomax.helpdesk;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "tickets")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private String category; // network, hardware, software, server

    /**
     * Danh tính người gửi, luôn lưu EMAIL đăng nhập vì mọi bộ lọc "ticket của tôi"
     * đều so khớp theo giá trị này. Không đổi sang tên hiển thị, sẽ vỡ phân quyền.
     */
    @Column(nullable = false)
    private String reporterName;

    /** Tên hiển thị tra từ AppUser lúc render, không lưu DB. Xem TicketReporterDisplayService. */
    @Transient
    private String reporterDisplayName;

    private String reporterDepartment;

    @Column(nullable = false)
    private String priority; // HIGH, MED, LOW

    @Column(nullable = false)
    private String status; // OPEN, PROGRESS, RESOLVED

    private String assignee; // tin, trinh, dinh

    private LocalDateTime createdAt;

    private LocalDateTime slaDeadline;

    private LocalDateTime estimatedCompletionTime; // Thời gian dự kiến hoàn thành

    private LocalDateTime completedAt; // Thời gian thực tế hoàn thành (khi chuyển sang RESOLVED)

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(columnDefinition = "TEXT")
    private String fixNote; // Ghi chú của IT/Admin về những gì đã fix khi hoàn thành

    private LocalDateTime itCompletedAt; // Thời gian IT hoàn thành xử lý
    private String resolvedBy; // Ai bấm báo hoàn thành (email) — người này không tự xác nhận được
    private LocalDateTime closedAt; // Thời gian đóng ticket chính thức

    @Column(columnDefinition = "TEXT")
    private String userFeedback; // Phản hồi / ghi chú của người dùng khi còn lỗi hoặc khi xác nhận

    @Column(columnDefinition = "TEXT")
    private String closeReason; // Lý do đóng ticket (User xác nhận, hoặc Tự động đóng sau 3 ngày)

    // Path to uploaded image (optional)
    private String imagePath;

    // Path to uploaded completion image (optional)
    private String completionImagePath;

    private String location; // Hà Nội, HCM
    private String managerApproval = "PENDING"; // PENDING, APPROVED, REJECTED
    private String itApproval = "PENDING"; // PENDING, APPROVED, REJECTED

    public Ticket() {
    }

    public LocalDateTime getItCompletedAt() { return itCompletedAt; }
    public void setItCompletedAt(LocalDateTime itCompletedAt) { this.itCompletedAt = itCompletedAt; }

    public LocalDateTime getClosedAt() { return closedAt; }
    public void setClosedAt(LocalDateTime closedAt) { this.closedAt = closedAt; }

    public String getUserFeedback() { return userFeedback; }
    public void setUserFeedback(String userFeedback) { this.userFeedback = userFeedback; }

    public String getCloseReason() { return closeReason; }

    /**
     * Lý do đóng để HIỂN THỊ: ticket cũ lưu "Người dùng (email) xác nhận..." → thay email người gửi bằng
     * họ tên (reporterDisplayName, điền lúc render). Không đổi dữ liệu đã lưu.
     */
    public String getCloseReasonDisplay() {
        if (closeReason == null || reporterName == null || reporterName.isBlank()
                || reporterDisplayName == null || reporterDisplayName.isBlank()) return closeReason;
        return closeReason.replaceAll("(?i)" + java.util.regex.Pattern.quote(reporterName.trim()),
                java.util.regex.Matcher.quoteReplacement(reporterDisplayName.trim()));
    }
    public void setCloseReason(String closeReason) { this.closeReason = closeReason; }

    public String getItCompletedAtStr() {
        if (itCompletedAt == null) return "";
        try {
            java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            return itCompletedAt.format(formatter);
        } catch (Exception e) {
            return "";
        }
    }

    public String getClosedAtStr() {
        if (closedAt == null) return "";
        try {
            java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            return closedAt.format(formatter);
        } catch (Exception e) {
            return "";
        }
    }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public String getManagerApproval() { return managerApproval; }
    public void setManagerApproval(String managerApproval) { this.managerApproval = managerApproval; }

    public String getItApproval() { return itApproval; }
    public void setItApproval(String itApproval) { this.itApproval = itApproval; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    
    public String getReporterName() { return reporterName; }
    public void setReporterName(String reporterName) { this.reporterName = reporterName; }

    /** Rơi về reporterName khi chưa tra được tên, để ô "Người gửi" không bao giờ trống. */
    public String getReporterDisplayName() {
        return reporterDisplayName != null && !reporterDisplayName.isBlank() ? reporterDisplayName : reporterName;
    }
    public void setReporterDisplayName(String reporterDisplayName) { this.reporterDisplayName = reporterDisplayName; }
    
    public String getReporterDepartment() { return reporterDepartment; }
    public void setReporterDepartment(String reporterDepartment) { this.reporterDepartment = reporterDepartment; }
    
    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    
    public String getAssignee() { return assignee; }
    public void setAssignee(String assignee) { this.assignee = assignee; }
    
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    /** Người đang xem có phải người gửi không — chỉ người gửi được xác nhận hoàn thành. Điền ở /ticket/detail, không lưu DB. */
    @Transient
    private boolean viewerIsReporter;

    public boolean isViewerIsReporter() { return viewerIsReporter; }
    public void setViewerIsReporter(boolean viewerIsReporter) { this.viewerIsReporter = viewerIsReporter; }

    /** Người đang xem có phải người xử lý không (đứng tên nhận việc hoặc đã bấm báo hoàn thành) — người xử lý không tự xác nhận, kể cả ticket do chính mình gửi. Không lưu DB. */
    @Transient
    private boolean viewerIsHandler;

    public boolean isViewerIsHandler() { return viewerIsHandler; }
    public void setViewerIsHandler(boolean viewerIsHandler) { this.viewerIsHandler = viewerIsHandler; }

    public String getResolvedBy() { return resolvedBy; }
    public void setResolvedBy(String resolvedBy) { this.resolvedBy = resolvedBy; }

    /**
     * Mốc hệ thống tự đóng ticket RESOLVED nếu người gửi không phản hồi: 3 ngày sau khi IT hoàn thành
     * (cùng mốc với TicketAutoCloseScheduler, chạy mỗi giờ nên có thể trễ tối đa 1 giờ).
     */
    public String getAutoCloseAtStr() {
        if (!"RESOLVED".equalsIgnoreCase(status)) return "";
        LocalDateTime ref = itCompletedAt != null ? itCompletedAt : (completedAt != null ? completedAt : createdAt);
        return ref == null ? "" : ref.plusDays(3).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy"));
    }

    /** Thời điểm gửi ticket dạng "HH:mm dd/MM/yyyy" cho hộp chi tiết (JSON /ticket/detail). */
    public String getCreatedAtStr() {
        return createdAt == null ? "" : createdAt.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy"));
    }
    
    public LocalDateTime getSlaDeadline() { return slaDeadline; }
    public void setSlaDeadline(LocalDateTime slaDeadline) { this.slaDeadline = slaDeadline; }
    
    public LocalDateTime getEstimatedCompletionTime() { return estimatedCompletionTime; }

    /**
     * Thời gian dự kiến hoàn thành là ước lượng của IT, KHÔNG được dời hạn cam kết
     * (slaDeadline) mà người yêu cầu đã chốt lúc tạo ticket. Chỉ điền vào slaDeadline
     * khi ticket chưa có hạn nào cả.
     */
    public void setEstimatedCompletionTime(LocalDateTime estimatedCompletionTime) {
        this.estimatedCompletionTime = estimatedCompletionTime;
        if (estimatedCompletionTime != null && this.slaDeadline == null) {
            this.slaDeadline = estimatedCompletionTime;
        }
    }

    public LocalDateTime getEffectiveSlaDeadline() {
        // Thời gian dự kiến hoàn thành (IT đặt lịch) là mốc quyết định hạn xử lý;
        // lịch hẹn SLA chỉ dùng khi ticket chưa đặt lịch.
        if (estimatedCompletionTime != null) {
            return estimatedCompletionTime;
        }
        if (slaDeadline != null) {
            return slaDeadline;
        }
        if (createdAt != null) {
            if ("HIGH".equalsIgnoreCase(priority)) {
                return createdAt.plusHours(3);
            } else if ("MED".equalsIgnoreCase(priority)) {
                return createdAt.plusHours(8);
            }
            return createdAt.plusDays(3);
        }
        return LocalDateTime.now().plusDays(3);
    }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }

    public String getCompletedAtStr() {
        if (completedAt == null) return "";
        try {
            java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            return completedAt.format(formatter);
        } catch (Exception e) {
            return "";
        }
    }

    /** Hạn hẹn xử lý dạng "HH:mm dd/MM/yyyy" để hiển thị chỉ đọc trên modal chi tiết. */
    public String getSlaDeadlineStr() {
        if (slaDeadline == null) return "";
        try {
            return slaDeadline.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy"));
        } catch (Exception e) {
            return "";
        }
    }

    public String getEstimatedCompletionTimeStr() {
        if (estimatedCompletionTime == null) return "";
        try {
            java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            return estimatedCompletionTime.format(formatter);
        } catch (Exception e) {
            return "";
        }
    }
    
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public String getFixNote() { return fixNote; }
    public void setFixNote(String fixNote) { this.fixNote = fixNote; }

    public String getImagePath() { return imagePath; }
    public void setImagePath(String imagePath) { this.imagePath = imagePath; }

    public String getCompletionImagePath() { return completionImagePath; }
    public void setCompletionImagePath(String completionImagePath) { this.completionImagePath = completionImagePath; }

    // Transient getter to get formatted ticket code, e.g. T047
    public String getTicketCode() {
        if (id == null) {
            return "T-NEW";
        }
        return "T" + String.format("%03d", id);
    }
}

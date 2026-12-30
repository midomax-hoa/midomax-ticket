package vn.midomax.helpdesk;

import jakarta.persistence.*;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Dự án đã lập (điều lệ + thành viên). Nối với công việc bằng tên: việc có {@code projectName} cùng
 * {@link #keyOf} với dự án thì thuộc dự án. Tên chưa lập dự án vẫn dùng như nhãn bình thường, luật xem cũ giữ nguyên.
 */
@Entity
@Table(name = "work_projects")
public class WorkProject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(name = "name_key", nullable = false, unique = true)
    private String nameKey; // luôn = keyOf(name), không đặt tay

    @Column(columnDefinition = "TEXT")
    private String goal;

    @Column(columnDefinition = "TEXT")
    private String scope;

    @Column(columnDefinition = "TEXT")
    private String successCriteria;

    @Column(columnDefinition = "TEXT")
    private String risks;

    @Column(length = 1000)
    private String charterUrl;

    private LocalDate startDate;

    private LocalDate endDate;

    @Column(nullable = false)
    private boolean closed;

    private String createdBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * Khoá so tên dự án, dùng cho CẢ dự án lẫn tên ghi ở công việc: bỏ khoảng trắng hai đầu, không phân biệt
     * hoa thường, giữ dấu ("Bán hàng" khác "Ban hang"). NFC để chữ có dấu gõ từ máy Mac (tổ hợp rời) vẫn khớp.
     */
    static String keyOf(String name) {
        return name == null ? "" : Normalizer.normalize(name, Normalizer.Form.NFC).trim().toLowerCase(Locale.ROOT);
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) {
        this.name = name;
        this.nameKey = keyOf(name);
    }
    public String getNameKey() { return nameKey; }
    public String getGoal() { return goal; }
    public void setGoal(String goal) { this.goal = goal; }
    public String getScope() { return scope; }
    public void setScope(String scope) { this.scope = scope; }
    public String getSuccessCriteria() { return successCriteria; }
    public void setSuccessCriteria(String successCriteria) { this.successCriteria = successCriteria; }
    public String getRisks() { return risks; }
    public void setRisks(String risks) { this.risks = risks; }
    public String getCharterUrl() { return charterUrl; }
    public void setCharterUrl(String charterUrl) { this.charterUrl = charterUrl; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public boolean isClosed() { return closed; }
    public void setClosed(boolean closed) { this.closed = closed; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}

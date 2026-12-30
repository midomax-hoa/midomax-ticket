package vn.midomax.helpdesk;

import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Một sprint của dự án. Việc cha trỏ tới sprint qua {@link WorkReport#getSprintId()}, việc con ăn theo việc cha. */
@Entity
@Table(name = "work_sprints")
@DynamicUpdate // chỉ ghi cột vừa đổi: lưu biên bản không đụng trạng thái / số liệu, và ngược lại
public class WorkSprint {

    public static final String PLANNED = "PLANNED", ACTIVE = "ACTIVE", CLOSED = "CLOSED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 1000)
    private String goal;

    private LocalDate startDate;

    private LocalDate endDate;

    @Column(nullable = false, length = 20)
    private String status = PLANNED;

    private String createdBy;

    private LocalDateTime createdAt;

    private LocalDateTime startedAt;

    private LocalDateTime closedAt;

    /** Số việc cha xong / tổng, chụp lại lúc đóng sprint; null khi chưa đóng. */
    private Integer closedDone;

    private Integer closedTotal;

    // Biên bản cuối sprint (WorkSprintNotesService): ô để trống lưu null; notesAt null = chưa có biên bản.
    @Column(columnDefinition = "TEXT")
    private String reviewNote;

    @Column(columnDefinition = "TEXT")
    private String retroGood;

    @Column(columnDefinition = "TEXT")
    private String retroImprove;

    @Column(columnDefinition = "TEXT")
    private String retroActions;

    private String notesBy;

    private LocalDateTime notesAt;

    @Column(nullable = false)
    private int notesVersion;

    /** Cả bốn ô đều trống là xoá biên bản. */
    void writeNotes(String reviewNote, String retroGood, String retroImprove, String retroActions, String by) {
        this.reviewNote = reviewNote;
        this.retroGood = retroGood;
        this.retroImprove = retroImprove;
        this.retroActions = retroActions;
        boolean empty = reviewNote == null && retroGood == null && retroImprove == null && retroActions == null;
        this.notesBy = empty ? null : by;
        this.notesAt = empty ? null : LocalDateTime.now();
        this.notesVersion++;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getProjectId() { return projectId; }
    public void setProjectId(Long projectId) { this.projectId = projectId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getGoal() { return goal; }
    public void setGoal(String goal) { this.goal = goal; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }
    public LocalDateTime getClosedAt() { return closedAt; }
    public void setClosedAt(LocalDateTime closedAt) { this.closedAt = closedAt; }
    public Integer getClosedDone() { return closedDone; }
    public void setClosedDone(Integer closedDone) { this.closedDone = closedDone; }
    public Integer getClosedTotal() { return closedTotal; }
    public void setClosedTotal(Integer closedTotal) { this.closedTotal = closedTotal; }
    public String getReviewNote() { return reviewNote; }
    public String getRetroGood() { return retroGood; }
    public String getRetroImprove() { return retroImprove; }
    public String getRetroActions() { return retroActions; }
    public String getNotesBy() { return notesBy; }
    public LocalDateTime getNotesAt() { return notesAt; }
    public int getNotesVersion() { return notesVersion; }
}

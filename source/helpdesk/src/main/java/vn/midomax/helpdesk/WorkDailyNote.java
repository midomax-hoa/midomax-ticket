package vn.midomax.helpdesk;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Ghi chép daily của một người trong một dự án vào một ngày. Ô để trống lưu null. */
@Entity
@Table(name = "work_daily_notes")
public class WorkDailyNote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(nullable = false)
    private String handle;

    @Column(name = "note_date", nullable = false)
    private LocalDate noteDate;

    @Column(columnDefinition = "TEXT")
    private String done;

    @Column(columnDefinition = "TEXT")
    private String plan;

    @Column(columnDefinition = "TEXT")
    private String blocker;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    protected WorkDailyNote() {
    }

    WorkDailyNote(Long projectId, String handle, LocalDate noteDate) {
        this.projectId = projectId;
        this.handle = WorkReportPeopleNames.handleOf(handle);
        this.noteDate = noteDate;
    }

    void write(String done, String plan, String blocker) {
        this.done = done;
        this.plan = plan;
        this.blocker = blocker;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getProjectId() { return projectId; }
    public String getHandle() { return handle; }
    public LocalDate getNoteDate() { return noteDate; }
    public String getDone() { return done; }
    public String getPlan() { return plan; }
    public String getBlocker() { return blocker; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}

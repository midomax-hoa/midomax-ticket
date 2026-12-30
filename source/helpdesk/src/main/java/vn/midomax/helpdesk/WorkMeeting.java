package vn.midomax.helpdesk;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;

/**
 * Một lịch họp của dự án, có thể lặp lại; từng buổi tính ra từ đây ({@link WorkMeetingOccurrences}), không lưu riêng.
 * Người dự = mọi thành viên của dự án tại thời điểm gửi mail.
 */
@Entity
@Table(name = "work_meetings")
public class WorkMeeting {

    public enum Type {
        DAILY("Họp nhanh hằng ngày (daily)"),
        PLANNING("Lập kế hoạch sprint"),
        REVIEW("Trình bày kết quả (review)"),
        RETRO("Rút kinh nghiệm (retro)"),
        OTHER("Khác");

        private final String label;

        Type(String label) { this.label = label; }

        public String getLabel() { return label; }

        static Type of(String raw) { return parse(Type.class, raw, "Hãy chọn loại cuộc họp."); }
    }

    public enum Repeat {
        NONE("Không lặp lại"),
        WEEKDAYS("Thứ 2 đến thứ 6"),
        WEEKLY("Hằng tuần");

        private final String label;

        Repeat(String label) { this.label = label; }

        public String getLabel() { return label; }

        static Repeat of(String raw) { return parse(Repeat.class, raw, "Hãy chọn cách lặp lại."); }
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(name = "sprint_id")
    private Long sprintId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR) // cột varchar, không phải kiểu ENUM của MySQL
    @Column(nullable = false, length = 20)
    private Type type;

    @Column(nullable = false, length = 200)
    private String title;

    /** Buổi đầu tiên. */
    @Column(nullable = false)
    private LocalDateTime startAt;

    @Column(nullable = false)
    private int durationMinutes;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Repeat repeatRule = Repeat.NONE;

    /** Ngày cuối còn họp; null khi không lặp. */
    private LocalDate repeatUntil;

    @Column(length = 1000)
    private String location;

    @Column(columnDefinition = "TEXT")
    private String agenda;

    /** null = không nhắc. */
    private Integer remindMinutes;

    /** SEQUENCE của tệp .ics: tăng mỗi lần đổi lịch hoặc huỷ để Outlook nhận ra bản mới hơn. */
    @Column(nullable = false)
    private int version;

    @Column(nullable = false)
    private boolean cancelled;

    private String createdBy;

    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String raw, String message) {
        try {
            return Enum.valueOf(type, raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(message);
        }
    }

    public Long getId() { return id; }
    public Long getProjectId() { return projectId; }
    public void setProjectId(Long projectId) { this.projectId = projectId; }
    public Long getSprintId() { return sprintId; }
    public void setSprintId(Long sprintId) { this.sprintId = sprintId; }
    public Type getType() { return type; }
    public void setType(Type type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public LocalDateTime getStartAt() { return startAt; }
    public void setStartAt(LocalDateTime startAt) { this.startAt = startAt; }
    public int getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(int durationMinutes) { this.durationMinutes = durationMinutes; }
    public Repeat getRepeatRule() { return repeatRule; }
    public void setRepeatRule(Repeat repeatRule) { this.repeatRule = repeatRule; }
    public LocalDate getRepeatUntil() { return repeatUntil; }
    public void setRepeatUntil(LocalDate repeatUntil) { this.repeatUntil = repeatUntil; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getAgenda() { return agenda; }
    public void setAgenda(String agenda) { this.agenda = agenda; }
    public Integer getRemindMinutes() { return remindMinutes; }
    public void setRemindMinutes(Integer remindMinutes) { this.remindMinutes = remindMinutes; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public boolean isCancelled() { return cancelled; }
    public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
}

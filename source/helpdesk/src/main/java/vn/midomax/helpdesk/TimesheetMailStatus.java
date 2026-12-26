package vn.midomax.helpdesk;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/**
 * Trạng thái gửi mail bảng công của MỘT nhân viên trong một tháng. Khoá theo app_users.id,
 * không theo mã chấm công vì mã trùng nhau giữa các máy chấm công.
 */
@Entity
@Table(name = "timesheet_mail_status",
        uniqueConstraints = @UniqueConstraint(columnNames = {"period", "user_id"}))
public class TimesheetMailStatus {

    public enum Status { QUEUED, SENDING, SENT, FAILED }

    private static final int ERROR_LENGTH = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 7)
    private String period;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false)
    private String email;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 16)
    private Status status;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Column(length = ERROR_LENGTH)
    private String error;

    @Column(name = "requested_by")
    private String requestedBy;

    @Column(name = "sender_email")
    private String senderEmail;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    protected TimesheetMailStatus() {
    }

    public TimesheetMailStatus(String period, Long userId) {
        this.period = period;
        this.userId = userId;
    }

    void queue(String email, String contentHash, String requestedBy, String senderEmail) {
        this.email = email;
        this.contentHash = contentHash;
        this.requestedBy = requestedBy;
        this.senderEmail = senderEmail;
        this.requestedAt = LocalDateTime.now();
        this.status = Status.QUEUED;
        this.error = null;
        this.sentAt = null;
    }

    void sending() {
        this.status = Status.SENDING;
    }

    void sent() {
        this.status = Status.SENT;
        this.sentAt = LocalDateTime.now();
        this.error = null;
    }

    void failed(String error) {
        this.status = Status.FAILED;
        this.error = error == null || error.length() <= ERROR_LENGTH ? error : error.substring(0, ERROR_LENGTH);
    }

    boolean isInProgress() {
        return status == Status.QUEUED || status == Status.SENDING;
    }

    public Long getId() { return id; }
    public String getPeriod() { return period; }
    public Long getUserId() { return userId; }
    public String getEmail() { return email; }
    public Status getStatus() { return status; }
    public String getContentHash() { return contentHash; }
    public String getError() { return error; }
    public String getRequestedBy() { return requestedBy; }
    public String getSenderEmail() { return senderEmail; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
    public LocalDateTime getSentAt() { return sentAt; }
}

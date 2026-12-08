package vn.midomax.helpdesk;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Một lượt thả cảm xúc (LIKE / HEART) của một người trên một bình luận công việc. */
@Entity
@Table(name = "work_comment_reactions",
        uniqueConstraints = @UniqueConstraint(name = "uk_work_comment_reaction", columnNames = {"comment_id", "username", "reaction"}))
public class WorkCommentReaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "comment_id", nullable = false)
    private Long commentId;

    /** Handle người thả (chữ thường, phần trước @) — cùng định dạng với currentHandle() ở controller. */
    @Column(nullable = false)
    private String username;

    @Column(nullable = false, length = 16)
    private String reaction;

    private LocalDateTime createdAt;

    public WorkCommentReaction() {
    }

    public WorkCommentReaction(Long commentId, String username, String reaction) {
        this.commentId = commentId;
        this.username = username;
        this.reaction = reaction;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public Long getCommentId() { return commentId; }
    public String getUsername() { return username; }
    public String getReaction() { return reaction; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

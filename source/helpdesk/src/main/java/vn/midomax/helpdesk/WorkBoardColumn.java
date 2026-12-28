package vn.midomax.helpdesk;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Một cột trên Bảng công việc (kiểu Trello). Tên tự đặt; {@code status} là trạng thái gốc của việc
 * (PLANNING / PROGRESS / COMPLETED) — kéo thẻ vào cột thì việc mang trạng thái này.
 * {@code review} = Ô ĐÁNH GIÁ (nhìn lại sau khi xong, vd "Tốt" / "Cần xem xét"): luôn là COMPLETED, việc kéo vào
 * không đổi trạng thái, chỉ mang thêm nhãn đánh giá = tên ô (xem {@link WorkBoardColumnService#reviewLabelOf}).
 */
@Entity
@Table(name = "work_board_columns")
public class WorkBoardColumn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false)
    private Integer position = 0;

    @Column(nullable = false)
    private boolean review;

    private String createdBy;

    private LocalDateTime createdAt;

    public WorkBoardColumn() {
    }

    public WorkBoardColumn(Long id, String name, String status, int position) {
        this.id = id;
        this.name = name;
        this.status = status;
        this.position = position;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getPosition() { return position; }
    public void setPosition(Integer position) { this.position = position; }
    public boolean isReview() { return review; }
    public void setReview(boolean review) { this.review = review; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}

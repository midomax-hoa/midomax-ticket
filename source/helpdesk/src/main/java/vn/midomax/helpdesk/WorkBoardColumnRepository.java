package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WorkBoardColumnRepository extends JpaRepository<WorkBoardColumn, Long> {
    List<WorkBoardColumn> findAllByOrderByPositionAscIdAsc();
    long countByStatus(String status);
    /** Số cột LÀM VIỆC (không tính ô đánh giá) của một trạng thái. */
    long countByStatusAndReviewFalse(String status);
}

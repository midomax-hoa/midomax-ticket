package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface WorkReportRepository extends JpaRepository<WorkReport, Long> {
    List<WorkReport> findAllByOrderByUpdatedAtDesc();
    List<WorkReport> findByAssigneeOrderByUpdatedAtDesc(String assignee);
    List<WorkReport> findByProjectNameOrderByUpdatedAtDesc(String projectName);
    List<WorkReport> findByStatusOrderByUpdatedAtDesc(String status);
    List<WorkReport> findByAssigneeAndProjectNameOrderByUpdatedAtDesc(String assignee, String projectName);
    List<WorkReport> findByParentIdOrderByCreatedAtAsc(Long parentId);

    /**
     * User có liên quan tới ít nhất 1 báo cáo (tạo / được giao / được tag)? Dùng để mở phân hệ
     * Báo cáo công việc cho người được tag dù phòng ban chưa được cấp. Watchers là CSV "a, b":
     * bỏ khoảng trắng rồi bọc dấu phẩy hai đầu để khớp đúng cả tên ("an" không khớp "anh").
     */
    @Query("select count(r) > 0 from WorkReport r where lower(r.assignee) = :h or lower(r.createdBy) = :h"
            + " or concat(',', replace(lower(coalesce(r.watchers, '')), ' ', ''), ',') like concat('%,', :h, ',%')")
    boolean isInvolved(@Param("h") String handle);

    /** Đặt cột + thứ tự thẻ trên Bảng. Câu UPDATE thẳng để không đụng updatedAt (sắp xếp "mới cập nhật"). */
    @Modifying(clearAutomatically = true)
    @Query("update WorkReport r set r.boardColumnId = :col, r.boardPosition = :pos where r.id = :id")
    int placeOnBoard(@Param("id") Long id, @Param("col") Long columnId, @Param("pos") Integer position);

    /** Xoá cột: thẻ trong cột về cột đầu tiên cùng trạng thái. */
    @Modifying(clearAutomatically = true)
    @Query("update WorkReport r set r.boardColumnId = null where r.boardColumnId = :col")
    int detachFromBoardColumn(@Param("col") Long columnId);

    /** Số việc đang nằm trong cột mà KHÔNG do :user tạo (:user đã viết thường, bỏ khoảng trắng hai đầu). */
    @Query("select count(r) from WorkReport r where r.boardColumnId = :col"
            + " and (r.createdBy is null or lower(trim(r.createdBy)) <> :user)")
    long countInColumnNotCreatedBy(@Param("col") Long columnId, @Param("user") String user);
}

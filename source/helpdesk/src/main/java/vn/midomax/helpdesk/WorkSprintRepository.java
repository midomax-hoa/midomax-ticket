package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface WorkSprintRepository extends JpaRepository<WorkSprint, Long> {

    List<WorkSprint> findByProjectIdOrderByIdAsc(Long projectId);

    List<WorkSprint> findByProjectIdIn(Collection<Long> projectIds);

    /** Không nạp entity: phải biết dự án để khoá TRƯỚC, rồi mới đọc trạng thái sprint. */
    @Query("select s.projectId from WorkSprint s where s.id = :id")
    Long projectIdOf(@Param("id") Long id);
}

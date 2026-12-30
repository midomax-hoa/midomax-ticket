package vn.midomax.helpdesk;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WorkProjectRepository extends JpaRepository<WorkProject, Long> {

    /** nameKey phải qua {@link WorkProject#keyOf}. */
    Optional<WorkProject> findByNameKey(String nameKey);

    List<WorkProject> findAllByOrderByClosedAscNameAsc();

    @Query("select p from WorkProject p where p.id in (select m.projectId from WorkProjectMember m where m.handle = :h)"
            + " order by p.closed asc, p.name asc")
    List<WorkProject> findOfMember(@Param("h") String handle);

    /** Khoá dòng dự án khi sửa cấu hình: hai người cùng lúc hạ vai trò hai PO không làm dự án hết PO. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from WorkProject p where p.id = :id")
    Optional<WorkProject> lockById(@Param("id") Long id);
}

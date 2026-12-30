package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WorkProjectMemberRepository extends JpaRepository<WorkProjectMember, Long> {

    /** Tên dự án (đã chuẩn hoá) + vai trò của một người. */
    interface ProjectRole {
        String getNameKey();
        WorkProjectRole getRole();
    }

    @Query("select p.nameKey as nameKey, m.role as role from WorkProjectMember m"
            + " join WorkProject p on p.id = m.projectId where m.handle = :h")
    List<ProjectRole> findProjectRoles(@Param("h") String handle);

    List<WorkProjectMember> findByProjectIdOrderByIdAsc(Long projectId);

    List<WorkProjectMember> findByProjectIdIn(java.util.Collection<Long> projectIds);

    List<WorkProjectMember> findByHandleOrderByProjectIdAsc(String handle);

    Optional<WorkProjectMember> findByProjectIdAndHandle(Long projectId, String handle);

    long countByProjectIdAndRole(Long projectId, WorkProjectRole role);
}

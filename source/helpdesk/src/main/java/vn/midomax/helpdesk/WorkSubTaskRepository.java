package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Collection;
import java.util.List;

@Repository
public interface WorkSubTaskRepository extends JpaRepository<WorkSubTask, Long> {
    List<WorkSubTask> findByWorkReportIdOrderByIdAsc(Long workReportId);
    List<WorkSubTask> findByWorkReportIdInOrderByIdAsc(Collection<Long> workReportIds);
    void deleteByWorkReportId(Long workReportId);
}

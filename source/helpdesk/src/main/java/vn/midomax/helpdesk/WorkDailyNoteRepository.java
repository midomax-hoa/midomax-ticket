package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WorkDailyNoteRepository extends JpaRepository<WorkDailyNote, Long> {

    List<WorkDailyNote> findByProjectIdAndNoteDate(Long projectId, LocalDate noteDate);

    Optional<WorkDailyNote> findByProjectIdAndHandleAndNoteDate(Long projectId, String handle, LocalDate noteDate);

    /** Lần ghi gần nhất trước ngày này: để điền sẵn ô "Hôm qua đã làm". */
    Optional<WorkDailyNote> findFirstByProjectIdAndHandleAndNoteDateBeforeOrderByNoteDateDesc(
            Long projectId, String handle, LocalDate noteDate);
}

package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface WorkMeetingRepository extends JpaRepository<WorkMeeting, Long> {

    List<WorkMeeting> findByProjectIdInAndCancelledFalse(Collection<Long> projectIds);

    /** Lịch họp có thể có buổi cần nhắc lúc này: còn hiệu lực, có đặt nhắc, dự án chưa đóng. Buổi cụ thể tính ở Java. */
    @Query("select m from WorkMeeting m join WorkProject p on p.id = m.projectId"
            + " where m.cancelled = false and p.closed = false and m.remindMinutes is not null"
            + " and m.startAt <= :latest and (m.startAt > :now or m.repeatUntil >= :today)")
    List<WorkMeeting> findRemindable(@Param("now") LocalDateTime now, @Param("latest") LocalDateTime latest,
                                     @Param("today") LocalDate today);

    /** Sprint bị xoá: cuộc họp vẫn còn, chỉ không gắn sprint nào. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update WorkMeeting m set m.sprintId = null where m.sprintId = :sprint")
    int clearSprint(@Param("sprint") Long sprintId);
}

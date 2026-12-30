package vn.midomax.helpdesk;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collections;

/**
 * Nhắc các buổi họp sắp bắt đầu. Mỗi buổi nhắc đúng một lần, kể cả khi chạy lại hay chạy trên hai máy chủ: ghi dòng
 * work_meeting_reminders (khoá duy nhất) TRƯỚC, ai ghi được thì người đó gửi. Buổi đã bắt đầu thì không nhắc bù.
 */
@Component
public class WorkMeetingReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(WorkMeetingReminderScheduler.class);

    private final WorkMeetingRepository meetings;
    private final WorkMeetingNotices notices;
    private final JdbcTemplate jdbc;

    public WorkMeetingReminderScheduler(WorkMeetingRepository meetings, WorkMeetingNotices notices, JdbcTemplate jdbc) {
        this.meetings = meetings;
        this.notices = notices;
        this.jdbc = jdbc;
    }

    /** Mỗi phút; đặt app.work-meeting.reminder-cron=- để tắt. */
    @Scheduled(cron = "${app.work-meeting.reminder-cron:0 * * * * *}")
    public void run() {
        try {
            remindDue(LocalDateTime.now());
        } catch (Exception e) {
            log.error("[LỊCH HỌP] Lượt nhắc họp lỗi: {}", e.getMessage(), e);
        }
    }

    /** Nhắc mọi buổi bắt đầu trong (now, now + số phút nhắc trước]. */
    void remindDue(LocalDateTime now) {
        LocalDateTime latest = now.plusMinutes(Collections.max(WorkMeetingService.REMINDERS));
        for (WorkMeeting m : meetings.findRemindable(now, latest, now.toLocalDate())) {
            // Một cuộc họp lỗi không được làm các cuộc khác mất lời nhắc
            try {
                LocalDateTime until = now.plusMinutes(m.getRemindMinutes());
                for (LocalDateTime at : WorkMeetingOccurrences.all(m)) {
                    if (at.isAfter(now) && !at.isAfter(until) && claim(m.getId(), at)) notices.remind(m, at);
                }
            } catch (Exception e) {
                log.error("[LỊCH HỌP] Không nhắc được cuộc họp {}: {}", m.getId(), e.getMessage(), e);
            }
        }
    }

    /** Không nằm trong giao dịch nào nên câu INSERT lưu ngay. @return false nếu buổi này đã được nhắc */
    private boolean claim(Long meetingId, LocalDateTime at) {
        try {
            jdbc.update("INSERT INTO work_meeting_reminders (meeting_id, occurrence_at, sent_at) VALUES (?, ?, ?)",
                    meetingId, at, LocalDateTime.now());
            return true;
        } catch (DuplicateKeyException alreadyReminded) {
            return false;
        }
    }
}

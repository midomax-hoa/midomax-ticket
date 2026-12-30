package vn.midomax.helpdesk;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

/**
 * Các buổi của một lịch họp. Phải khớp RRULE trong {@link WorkMeetingIcs}, kẻo Outlook và trang web hiện khác nhau:
 * lặp thứ 2–6 luôn bắt đầu vào ngày làm việc (WorkMeetingService chặn), ngày cuối vẫn họp.
 */
final class WorkMeetingOccurrences {

    private WorkMeetingOccurrences() {
    }

    /** Giờ bắt đầu của mọi buổi, theo thứ tự. */
    static List<LocalDateTime> all(WorkMeeting m) {
        LocalDateTime start = m.getStartAt();
        LocalDate until = m.getRepeatUntil();
        if (m.getRepeatRule() == WorkMeeting.Repeat.NONE || until == null) return List.of(start);
        int step = m.getRepeatRule() == WorkMeeting.Repeat.WEEKLY ? 7 : 1;
        return Stream.iterate(start, d -> !d.toLocalDate().isAfter(until), d -> d.plusDays(step))
                .filter(d -> step == 7 || !isWeekend(d.toLocalDate())).toList();
    }

    /** Các buổi bắt đầu trong [from, to). */
    static List<LocalDateTime> between(WorkMeeting m, LocalDateTime from, LocalDateTime to) {
        return all(m).stream().filter(d -> !d.isBefore(from) && d.isBefore(to)).toList();
    }

    /** Buổi đang diễn ra hoặc sắp tới; null = mọi buổi đã xong. */
    static LocalDateTime next(WorkMeeting m, LocalDateTime now) {
        return all(m).stream().filter(d -> d.plusMinutes(m.getDurationMinutes()).isAfter(now)).findFirst().orElse(null);
    }

    /** Hôm nay có buổi đã họp xong. */
    static boolean finishedToday(WorkMeeting m, LocalDateTime now) {
        LocalDateTime today = now.toLocalDate().atStartOfDay();
        return between(m, today, today.plusDays(1)).stream().anyMatch(d -> !d.plusMinutes(m.getDurationMinutes()).isAfter(now));
    }

    static boolean isWeekend(LocalDate d) {
        return d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY;
    }
}

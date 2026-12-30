package vn.midomax.helpdesk;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Câu chữ về lịch họp, dùng chung cho trang dự án, tab Lịch, mail và chuông. */
final class WorkMeetingText {

    /** Cắt cho vừa cột; không cắt đôi một biểu tượng cảm xúc. */
    static String cut(String text, int max) {
        if (text.length() <= max) return text;
        int end = max - 1;
        if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
        return text.substring(0, end) + "…";
    }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private WorkMeetingText() {
    }

    /** "Thứ 2, 04/01/2027, 09:00–09:15" */
    static String when(LocalDateTime start, int minutes) {
        return weekday(start.getDayOfWeek()) + ", " + start.format(DATE) + ", " + start.format(TIME)
                + "–" + start.plusMinutes(minutes).format(TIME);
    }

    /** "Thứ 2 đến thứ 6, tới hết ngày 29/01/2027"; null khi không lặp. */
    static String repeat(WorkMeeting m) {
        if (m.getRepeatRule() == WorkMeeting.Repeat.NONE) return null;
        String rule = m.getRepeatRule() == WorkMeeting.Repeat.WEEKLY
                ? "Hằng tuần vào " + weekday(m.getStartAt().getDayOfWeek()).toLowerCase() : m.getRepeatRule().getLabel();
        return rule + ", tới hết ngày " + m.getRepeatUntil().format(DATE);
    }

    static String remind(WorkMeeting m) {
        return m.getRemindMinutes() == null ? "Không nhắc" : "Nhắc trước " + m.getRemindMinutes() + " phút";
    }

    static String time(LocalDateTime at) {
        return at.format(TIME);
    }

    static String date(LocalDateTime at) {
        return at.format(DATE);
    }

    /** Link vào họp nếu nơi họp là một địa chỉ http(s) và không có gì khác; ngược lại null (chỉ hiện chữ). */
    static String joinUrl(String location) {
        return location != null && location.matches("(?i)https?://\\S+") ? location : null;
    }

    private static String weekday(DayOfWeek d) {
        return d == DayOfWeek.SUNDAY ? "Chủ nhật" : "Thứ " + (d.getValue() + 1);
    }
}

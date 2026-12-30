package vn.midomax.helpdesk;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Tệp lịch .ics (RFC 5545) cho một lịch họp đang có hiệu lực. UID không đổi suốt đời cuộc họp, SEQUENCE = version, để
 * chương trình lịch nhận ra bản mới. Tệp kiểu PUBLISH không xoá được cuộc họp khỏi lịch, nên huỷ họp không gửi tệp.
 * Giờ ghi theo Asia/Ho_Chi_Minh (không có giờ mùa hè).
 */
final class WorkMeetingIcs {

    static final String CONTENT_TYPE = "text/calendar; charset=utf-8; method=PUBLISH";

    private static final String ZONE = "Asia/Ho_Chi_Minh";
    private static final DateTimeFormatter LOCAL = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");
    private static final int MAX_OCTETS = 75;

    private WorkMeetingIcs() {
    }

    /** pageUrl: link mở cuộc họp trên trang web; tên miền của nó nằm trong UID để máy thử và máy thật không trùng nhau. */
    static byte[] build(WorkMeeting m, String projectName, String pageUrl, String organizerEmail) {
        StringBuilder s = new StringBuilder();
        line(s, "BEGIN:VCALENDAR");
        line(s, "VERSION:2.0");
        line(s, "PRODID:-//Midomax//IT Portal//VI");
        line(s, "CALSCALE:GREGORIAN");
        line(s, "METHOD:PUBLISH");
        line(s, "BEGIN:VTIMEZONE");
        line(s, "TZID:" + ZONE);
        line(s, "BEGIN:STANDARD");
        line(s, "DTSTART:19700101T000000");
        line(s, "TZOFFSETFROM:+0700");
        line(s, "TZOFFSETTO:+0700");
        line(s, "TZNAME:+07");
        line(s, "END:STANDARD");
        line(s, "END:VTIMEZONE");
        line(s, "BEGIN:VEVENT");
        line(s, "UID:work-meeting-" + m.getId() + "@" + URI.create(pageUrl).getHost());
        line(s, "ORGANIZER;CN=\"Midomax IT Portal\":mailto:" + organizerEmail);
        line(s, "SEQUENCE:" + m.getVersion());
        line(s, "DTSTAMP:" + utc(LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC)));
        line(s, "DTSTART;TZID=" + ZONE + ":" + m.getStartAt().format(LOCAL));
        line(s, "DTEND;TZID=" + ZONE + ":" + m.getStartAt().plusMinutes(m.getDurationMinutes()).format(LOCAL));
        String rule = rule(m);
        if (rule != null) line(s, "RRULE:" + rule);
        line(s, "SUMMARY:" + escape(m.getTitle()));
        line(s, "DESCRIPTION:" + escape("Dự án: " + projectName + (m.getAgenda() == null ? "" : "\n" + m.getAgenda()) + "\n" + pageUrl));
        if (m.getLocation() != null) line(s, "LOCATION:" + escape(m.getLocation()));
        line(s, "URL:" + pageUrl);
        line(s, "STATUS:CONFIRMED");
        line(s, "END:VEVENT");
        line(s, "END:VCALENDAR");
        return s.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String rule(WorkMeeting m) {
        if (m.getRepeatRule() == WorkMeeting.Repeat.NONE) return null;
        String days = m.getRepeatRule() == WorkMeeting.Repeat.WEEKDAYS ? "MO,TU,WE,TH,FR"
                : m.getStartAt().getDayOfWeek().name().substring(0, 2);
        // DTSTART có TZID thì UNTIL bắt buộc theo giờ UTC; lấy cuối ngày để buổi của ngày cuối vẫn được tính
        LocalDateTime until = m.getRepeatUntil().atTime(23, 59, 59).atZone(ZoneId.of(ZONE))
                .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
        return "FREQ=WEEKLY;BYDAY=" + days + ";UNTIL=" + utc(until);
    }

    private static String utc(LocalDateTime t) {
        return t.format(LOCAL) + "Z";
    }

    static String escape(String text) {
        return text.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                .replaceAll("\\r\\n|\\r|\\n", "\\\\n").replaceAll("[\\p{Cntrl}&&[^\\t]]", "");
    }

    /** Gập dòng dài hơn 75 octet; dòng tiếp bắt đầu bằng một dấu cách. Không cắt giữa một ký tự UTF-8. */
    static void line(StringBuilder out, String content) {
        int used = 0;
        for (int i = 0; i < content.length(); ) {
            String ch = new String(Character.toChars(content.codePointAt(i)));
            int size = ch.getBytes(StandardCharsets.UTF_8).length;
            if (used + size > MAX_OCTETS) {
                out.append("\r\n ");
                used = 1;
            }
            out.append(ch);
            used += size;
            i += ch.length();
        }
        out.append("\r\n");
    }
}

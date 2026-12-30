package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Các buổi của lịch lặp và tệp .ics phải nói cùng một điều. */
class WorkMeetingIcsAndOccurrencesTest {

    private static final LocalDateTime MONDAY = LocalDateTime.of(2027, 1, 4, 9, 0);

    private static WorkMeeting meeting(LocalDateTime start, WorkMeeting.Repeat repeat, LocalDate until) {
        WorkMeeting m = new WorkMeeting();
        m.setType(WorkMeeting.Type.DAILY);
        m.setTitle("Họp nhóm");
        m.setStartAt(start);
        m.setDurationMinutes(15);
        m.setRepeatRule(repeat);
        m.setRepeatUntil(until);
        m.setCreatedBy("an");
        return m;
    }

    private static String ics(WorkMeeting m) {
        return new String(WorkMeetingIcs.build(m, "Dự án X", "https://it.example/work-reports/meetings/1", "it@midomax.example"), StandardCharsets.UTF_8);
    }

    /** Nối lại các dòng đã gập. */
    private static List<String> lines(String ics) {
        return Arrays.asList(ics.replace("\r\n ", "").split("\r\n"));
    }

    // ===== Các buổi =====

    @Test
    void weekdaysSkipWeekendAndIncludeLastDay() {
        WorkMeeting m = meeting(MONDAY.plusDays(3), WorkMeeting.Repeat.WEEKDAYS, LocalDate.of(2027, 1, 12)); // thứ 5 → thứ 3
        assertThat(WorkMeetingOccurrences.all(m)).extracting(d -> d.getDayOfMonth()).containsExactly(7, 8, 11, 12);
        // Ngày cuối rơi vào Chủ nhật
        m.setRepeatUntil(LocalDate.of(2027, 1, 10));
        assertThat(WorkMeetingOccurrences.all(m)).extracting(d -> d.getDayOfMonth()).containsExactly(7, 8);
    }

    @Test
    void weeklyKeepsWeekdayAndSingleHappensOnce() {
        WorkMeeting weekly = meeting(MONDAY.plusDays(5), WorkMeeting.Repeat.WEEKLY, LocalDate.of(2027, 1, 23)); // thứ 7 vẫn được
        assertThat(WorkMeetingOccurrences.all(weekly)).extracting(d -> d.getDayOfMonth()).containsExactly(9, 16, 23);
        assertThat(WorkMeetingOccurrences.all(meeting(MONDAY, WorkMeeting.Repeat.NONE, null))).containsExactly(MONDAY);
    }

    @Test
    void betweenAndNextRespectBoundaries() {
        WorkMeeting m = meeting(MONDAY, WorkMeeting.Repeat.WEEKDAYS, LocalDate.of(2027, 1, 8));
        assertThat(WorkMeetingOccurrences.between(m, MONDAY.plusDays(1), MONDAY.plusDays(3))).containsExactly(MONDAY.plusDays(1), MONDAY.plusDays(2));
        assertThat(WorkMeetingOccurrences.next(m, MONDAY.plusMinutes(14))).isEqualTo(MONDAY); // đang họp
        assertThat(WorkMeetingOccurrences.next(m, MONDAY.plusMinutes(15))).isEqualTo(MONDAY.plusDays(1));
        assertThat(WorkMeetingOccurrences.next(m, MONDAY.plusDays(4).plusHours(1))).isNull();
    }

    // ===== Tệp .ics =====

    @Test
    void weekdaySeriesHasLocalTimeAndMatchingRule() {
        WorkMeeting m = meeting(MONDAY, WorkMeeting.Repeat.WEEKDAYS, LocalDate.of(2027, 1, 29));
        m.setVersion(3);
        assertThat(lines(ics(m))).contains("BEGIN:VCALENDAR", "METHOD:PUBLISH", "TZID:Asia/Ho_Chi_Minh", "TZOFFSETTO:+0700",
                "DTSTART;TZID=Asia/Ho_Chi_Minh:20270104T090000", "DTEND;TZID=Asia/Ho_Chi_Minh:20270104T091500",
                "RRULE:FREQ=WEEKLY;BYDAY=MO,TU,WE,TH,FR;UNTIL=20270129T165959Z", // 23:59:59 giờ Việt Nam
                "SEQUENCE:3", "UID:work-meeting-null@it.example",
                "ORGANIZER;CN=\"Midomax IT Portal\":mailto:it@midomax.example", "STATUS:CONFIRMED", "END:VCALENDAR");
        assertThat(ics(m)).doesNotContain("LOCATION");
    }

    @Test
    void weeklyRuleNamesItsDayAndSingleHasNoRule() {
        assertThat(ics(meeting(MONDAY.plusDays(2), WorkMeeting.Repeat.WEEKLY, LocalDate.of(2027, 2, 3)))).contains("BYDAY=WE;UNTIL=20270203T165959Z");
        assertThat(ics(meeting(MONDAY, WorkMeeting.Repeat.NONE, null))).doesNotContain("RRULE");
    }

    @Test
    void textIsEscaped() {
        WorkMeeting m = meeting(MONDAY, WorkMeeting.Repeat.NONE, null);
        m.setTitle("A, B; C\\D");
        m.setAgenda("Dòng 1\r\nEND:VEVENT\nDòng 3\u0007");
        m.setLocation("Tầng 2, phòng 1");
        assertThat(lines(ics(m))).contains("SUMMARY:A\\, B\\; C\\\\D", "LOCATION:Tầng 2\\, phòng 1",
                "DESCRIPTION:Dự án: Dự án X\\nDòng 1\\nEND:VEVENT\\nDòng 3\\nhttps://it.example/work-reports/meetings/1")
                .filteredOn("END:VEVENT"::equals).hasSize(1);
    }

    @Test
    void longLinesFoldAt75OctetsWithoutBreakingCharacters() {
        WorkMeeting m = meeting(MONDAY, WorkMeeting.Repeat.NONE, null);
        String agenda = "Đánh giá kết quả sprint 🎯 và những điều cần cải thiện ".repeat(12).trim();
        m.setAgenda(agenda);
        String text = ics(m);
        assertThat(text.replace("\r\n", "")).doesNotContain("\r", "\n", "\uFFFD"); // chỉ xuống dòng bằng CRLF
        for (String line : text.split("\r\n")) assertThat(line.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(75);
        assertThat(String.join("\n", lines(text))).contains(agenda);
    }

    // ===== Câu chữ =====

    @Test
    void cutFitsColumnWithoutBreakingEmoji() {
        assertThat(WorkMeetingText.cut("abc", 3)).isEqualTo("abc");
        assertThat(WorkMeetingText.cut("abcd", 3)).isEqualTo("ab…");
        assertThat(WorkMeetingText.cut("a🎯bc", 3)).isEqualTo("a…");
    }

    @Test
    void scriptJsonHasNoCharacterThatEndsTheScript() throws Exception {
        String title = "<!--<script></script>&\u2028Họp \"a\"";
        String json = new InlineScriptJson().of(List.of(title));
        assertThat(json).doesNotContain("<", ">", "&", "\u2028").contains("Họp");
        assertThat(new com.fasterxml.jackson.databind.ObjectMapper().readValue(json, List.class)).isEqualTo(List.of(title));
    }

    @Test
    void wordingAndJoinLink() {
        WorkMeeting m = meeting(MONDAY, WorkMeeting.Repeat.WEEKDAYS, LocalDate.of(2027, 1, 29));
        assertThat(WorkMeetingText.when(MONDAY, 15)).isEqualTo("Thứ 2, 04/01/2027, 09:00–09:15");
        assertThat(WorkMeetingText.when(MONDAY.plusDays(6), 60)).startsWith("Chủ nhật, 10/01/2027");
        assertThat(WorkMeetingText.repeat(m)).isEqualTo("Thứ 2 đến thứ 6, tới hết ngày 29/01/2027");
        assertThat(WorkMeetingText.joinUrl("https://teams.microsoft.com/l/1?a=b")).isNotNull();
        for (String text : new String[]{"javascript:alert(1)", "Phòng 1 https://x.vn", "ftp://x", null}) {
            assertThat(WorkMeetingText.joinUrl(text)).isNull();
        }
    }
}

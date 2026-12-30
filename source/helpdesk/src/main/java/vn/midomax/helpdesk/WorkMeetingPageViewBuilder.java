package vn.midomax.helpdesk;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/** Dữ liệu tab Lịch họp ở trang dự án. KHÔNG kiểm vai trò: controller chỉ gọi khi người xem ở trong dự án. */
@Component
public class WorkMeetingPageViewBuilder {

    /** Một lịch họp còn buổi sắp tới; form: giá trị cho hộp thoại sửa. */
    public record Row(Long id, String title, String type, String when, boolean repeating, String repeat, String location,
                      String joinUrl, String agenda, String remind, String sprintName, String organizer, Map<String, String> form) {}

    private final WorkMeetingRepository meetings;
    private final WorkSprintRepository sprints;

    WorkMeetingPageViewBuilder(WorkMeetingRepository meetings, WorkSprintRepository sprints) {
        this.meetings = meetings;
        this.sprints = sprints;
    }

    Map<String, Object> tab(WorkProject project, WorkReportPeopleNames people) {
        LocalDateTime now = LocalDateTime.now();
        List<WorkSprint> all = sprints.findByProjectIdOrderByIdAsc(project.getId()).stream().sorted(WorkSprintSummary.ORDER).toList();
        Map<Long, String> sprintNames = new HashMap<>();
        all.forEach(s -> sprintNames.put(s.getId(), s.getName()));
        Map<WorkMeeting, LocalDateTime> next = new HashMap<>();
        for (WorkMeeting m : meetings.findByProjectIdInAndCancelledFalse(List.of(project.getId()))) {
            LocalDateTime at = WorkMeetingOccurrences.next(m, now);
            if (at != null) next.put(m, at);
        }
        Map<String, Object> model = new HashMap<>();
        model.put("meetingRows", next.entrySet().stream()
                .sorted(Map.Entry.<WorkMeeting, LocalDateTime>comparingByValue().thenComparing(e -> e.getKey().getId()))
                .map(e -> row(e.getKey(), e.getValue(), sprintNames, people)).toList());
        model.put("newMeeting", newForm());
        model.put("meetingSprints", all);
        model.put("meetingTypes", WorkMeeting.Type.values());
        model.put("meetingRepeats", WorkMeeting.Repeat.values());
        model.put("meetingDurations", WorkMeetingService.DURATIONS);
        model.put("meetingReminders", WorkMeetingService.REMINDERS);
        return model;
    }

    /** Câu thêm vào hộp hỏi lại khi đóng dự án; không còn buổi họp nào sắp tới thì trống. */
    String closeWarning(Long projectId, boolean canManage) {
        LocalDateTime now = LocalDateTime.now();
        long left = meetings.findByProjectIdInAndCancelledFalse(List.of(projectId)).stream()
                .filter(m -> WorkMeetingOccurrences.next(m, now) != null).count();
        return left == 0 ? "" : "\n\nDự án còn " + left + " lịch họp sắp tới. Đóng dự án thì trang web không nhắc họp nữa, cũng không báo cho ai, "
                + "còn thành viên nào đã thêm vào Outlook thì vẫn thấy các buổi họp đó. "
                + (canManage ? "Nên dừng lại, vào tab Lịch họp huỷ các lịch này trước rồi mới đóng."
                             : "Nên nhờ Product Owner hoặc Scrum Master huỷ các lịch này trước rồi mới đóng.");
    }

    private static Row row(WorkMeeting m, LocalDateTime at, Map<Long, String> sprintNames, WorkReportPeopleNames people) {
        return new Row(m.getId(), m.getTitle(), m.getType().getLabel(), WorkMeetingText.when(at, m.getDurationMinutes()),
                m.getRepeatRule() != WorkMeeting.Repeat.NONE, WorkMeetingText.repeat(m), m.getLocation(),
                WorkMeetingText.joinUrl(m.getLocation()), m.getAgenda(), WorkMeetingText.remind(m),
                sprintNames.get(m.getSprintId()), people.name(m.getCreatedBy()), formOf(m));
    }

    /** Tên ô trùng tên tham số mà WorkMeetingController đọc. */
    private static Map<String, String> formOf(WorkMeeting m) {
        Map<String, String> f = new HashMap<>();
        f.put("version", String.valueOf(m.getVersion()));
        f.put("type", m.getType().name());
        f.put("title", m.getTitle());
        f.put("date", m.getStartAt().toLocalDate().toString());
        f.put("time", WorkMeetingText.time(m.getStartAt()));
        f.put("duration", String.valueOf(m.getDurationMinutes()));
        f.put("repeat", m.getRepeatRule().name());
        f.put("repeatUntil", Objects.toString(m.getRepeatUntil(), m.getStartAt().toLocalDate().plusWeeks(4).toString()));
        f.put("location", m.getLocation());
        f.put("agenda", m.getAgenda());
        f.put("remind", Objects.toString(m.getRemindMinutes(), ""));
        f.put("sprintId", Objects.toString(m.getSprintId(), ""));
        return f;
    }

    /** Gợi ý khi đặt mới: họp nhanh 15 phút lúc 9 giờ của ngày làm việc kế tiếp. */
    private static Map<String, String> newForm() {
        LocalDate day = LocalDate.now().plusDays(1);
        while (WorkMeetingOccurrences.isWeekend(day)) day = day.plusDays(1);
        return Map.of("type", WorkMeeting.Type.DAILY.name(), "date", day.toString(), "time", "09:00", "duration", "15",
                "repeat", WorkMeeting.Repeat.NONE.name(), "repeatUntil", day.plusWeeks(4).toString(), "remind", "15");
    }
}

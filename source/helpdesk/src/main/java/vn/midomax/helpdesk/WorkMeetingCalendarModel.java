package vn.midomax.helpdesk;

import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Buổi họp trên tab Lịch của Theo dõi công việc: chỉ của các dự án người xem THAM GIA, theo bộ lọc dự án / sprint đang
 * chọn (lọc người hay trạng thái không ẩn cuộc họp). Nội dung nằm riêng ở meetingDetails để chuỗi họp hằng ngày không
 * lặp lại cả nội dung ở từng buổi. Số câu truy vấn không phụ thuộc số dự án.
 */
@Component
class WorkMeetingCalendarModel {

    private static final int DAYS_BACK = 60, DAYS_AHEAD = WorkMeetingService.MAX_DAYS_AHEAD;
    private static final DateTimeFormatter KEY = DateTimeFormatter.ofPattern("yyyyMMddHHmm");

    private final WorkProjectService projects;
    private final WorkMeetingRepository meetings;
    private final WorkProjectMemberRepository members;
    private final WorkSprintRepository sprints;

    WorkMeetingCalendarModel(WorkProjectService projects, WorkMeetingRepository meetings,
                             WorkProjectMemberRepository members, WorkSprintRepository sprints) {
        this.projects = projects;
        this.meetings = meetings;
        this.members = members;
        this.sprints = sprints;
    }

    /** Đặt meetingEvents (từng buổi) + meetingDetails (id cuộc họp → nội dung). Phải gọi sau WorkReportSprintPageModel.apply. */
    void apply(String me, List<String> projectNames, WorkReportPeopleNames people, Model model) {
        List<Map<String, Object>> events = new ArrayList<>();
        Map<String, Map<String, Object>> details = new LinkedHashMap<>();
        model.addAttribute("meetingEvents", events);
        model.addAttribute("meetingDetails", details);

        Set<String> keys = projectNames.stream().map(WorkProject::keyOf).collect(Collectors.toSet());
        Map<Long, WorkProject> mine = projects.projectsOf(me).stream()
                .filter(p -> keys.isEmpty() || keys.contains(p.getNameKey()))
                .collect(Collectors.toMap(WorkProject::getId, Function.identity()));
        if (mine.isEmpty()) return;
        Collection<?> sprint = model.getAttribute("currentSprint") instanceof Collection<?> c ? c : List.of();
        List<WorkMeeting> list = meetings.findByProjectIdInAndCancelledFalse(mine.keySet()).stream()
                .filter(m -> sprint.isEmpty() || (m.getSprintId() != null && sprint.contains(m.getSprintId()))).toList();
        if (list.isEmpty()) return;

        Map<Long, List<Map<String, Object>>> attendees = members.findByProjectIdIn(mine.keySet()).stream()
                .sorted(Comparator.comparing(WorkProjectMember::getHandle, people.byName()))
                .collect(Collectors.groupingBy(WorkProjectMember::getProjectId, Collectors.mapping(m -> person(m.getHandle(), people), Collectors.toList())));
        Map<Long, String> sprintNames = sprints.findByProjectIdIn(mine.keySet()).stream()
                .collect(Collectors.toMap(WorkSprint::getId, WorkSprint::getName));
        for (WorkMeeting m : list) {
            List<LocalDateTime> shown = WorkMeetingOccurrences.between(m, windowStart(), windowEnd());
            if (shown.isEmpty()) continue;
            details.put(m.getId().toString(), detail(m, mine.get(m.getProjectId()), attendees.getOrDefault(m.getProjectId(), List.of()),
                    sprintNames.get(m.getSprintId()), people));
            for (LocalDateTime at : shown) events.add(event(m, at));
        }
    }

    /** Buổi này có nằm trong khoảng ngày mà tab Lịch hiện không. */
    static boolean shows(LocalDateTime at) {
        return !at.isBefore(windowStart()) && at.isBefore(windowEnd());
    }

    private static LocalDateTime windowStart() {
        return LocalDate.now().minusDays(DAYS_BACK).atStartOfDay();
    }

    private static LocalDateTime windowEnd() {
        return LocalDate.now().plusDays(DAYS_AHEAD + 1L).atStartOfDay();
    }

    /** Mã của một buổi; có chữ và gạch nối nên không thể trùng id công việc. */
    static String eventKey(WorkMeeting m, LocalDateTime at) {
        return "meeting-" + m.getId() + "-" + at.format(KEY);
    }

    private static Map<String, Object> event(WorkMeeting m, LocalDateTime at) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("id", eventKey(m, at));
        e.put("title", m.getTitle());
        e.put("start", at.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        e.put("end", at.plusMinutes(m.getDurationMinutes()).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        e.put("editable", false);
        e.put("className", "wr-cal-meet");
        e.put("extendedProps", Map.of("meeting", m.getId().toString(), "when", WorkMeetingText.when(at, m.getDurationMinutes())));
        return e;
    }

    private static Map<String, Object> detail(WorkMeeting m, WorkProject p, List<Map<String, Object>> attendees, String sprintName,
                                              WorkReportPeopleNames people) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("title", m.getTitle());
        d.put("type", m.getType().getLabel());
        d.put("project", p.getName());
        d.put("projectId", p.getId());
        d.put("closed", p.isClosed());
        d.put("daily", m.getType() == WorkMeeting.Type.DAILY && !p.isClosed()); // có link "Ghi daily"
        d.put("repeat", WorkMeetingText.repeat(m));
        d.put("location", m.getLocation());
        d.put("joinUrl", WorkMeetingText.joinUrl(m.getLocation()));
        d.put("agenda", m.getAgenda());
        d.put("organizer", people.name(m.getCreatedBy()));
        d.put("attendees", attendees);
        d.put("sprintId", sprintName == null ? null : m.getSprintId());
        d.put("sprint", sprintName);
        return d;
    }

    private static Map<String, Object> person(String handle, WorkReportPeopleNames people) {
        return Map.of("name", people.name(handle), "initial", people.initial(handle),
                "color", WorkReportTimelineAndDashboardViewBuilder.colorOf(handle));
    }
}

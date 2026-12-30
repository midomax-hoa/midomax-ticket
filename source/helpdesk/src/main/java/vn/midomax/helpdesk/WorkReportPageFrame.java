package vn.midomax.helpdesk;

import org.springframework.stereotype.Component;
import org.springframework.ui.Model;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Số liệu cho khung đầu trang của Theo dõi công việc (avatar, "việc đang giao cho bạn", hàng tab:
 * fragments/work-report-page-header-and-filters :: panelTop). Bảng, Danh sách… và các trang Dự án dùng chung khung này,
 * nên chuyển tab không thấy như sang trang khác.
 */
@Component
class WorkReportPageFrame {

    /** Tên chế độ xem của tab Dự án, chỉ để tô tab đang mở (không phải giá trị ?view=). */
    static final String PROJECTS = "projects";

    private final WorkReportTimelineAndDashboardViewBuilder colors;

    WorkReportPageFrame(WorkReportTimelineAndDashboardViewBuilder colors) {
        this.colors = colors;
    }

    /** Bộ đếm và hai danh sách "việc của tôi"; visible = mọi việc người này được thấy, kể cả Backlog. */
    void counters(List<WorkReport> visible, String me, Model model) {
        List<WorkReport> onBoard = WorkReportBacklogViewBuilder.excludeBacklog(visible);
        LocalDateTime now = LocalDateTime.now();
        model.addAttribute("backlogCount", WorkReportBacklogViewBuilder.build(visible, "ALL", WorkReportProjectFilter.ALL).size());
        model.addAttribute("headerCounters", colors.headerCounters(onBoard, me));
        model.addAttribute("myAssignedTasks", WorkReportPersonalTaskList.assigned(onBoard, me, now));
        model.addAttribute("myWaitingTasks", WorkReportPersonalTaskList.waiting(onBoard, me, now));
    }

    /**
     * Mọi người có thể giao việc, xếp theo họ tên: TOÀN BỘ tài khoản, không lọc theo role (ai cũng có thể được tag
     * hoặc giao việc con), thêm người phụ trách không còn tài khoản.
     */
    static Set<String> assignees(List<AppUser> users, WorkReportPeopleNames people, List<WorkReport> tasks) {
        Set<String> all = new TreeSet<>(people.byName());
        tasks.stream().map(WorkReport::getAssignee).filter(a -> a != null && !a.isEmpty()).forEach(all::add);
        users.stream().map(u -> WorkReportPeopleNames.handleOf(u.getEmail())).filter(h -> !h.isEmpty()).forEach(all::add);
        return all;
    }

    /** Khung cho trang Dự án. Gọi SAU khi nạp dữ liệu của trang: giữ thêm màu trang đó đã đặt ở wrColors. */
    void applyToProjectPage(List<WorkReport> visible, List<AppUser> users, WorkReportPeopleNames people, String me, Model model) {
        counters(visible, me, model);
        Set<String> assignees = assignees(users, people, WorkReportBacklogViewBuilder.excludeBacklog(visible));
        Map<String, Integer> palette = new HashMap<>(colors.colorMap(assignees, visible.stream()
                .map(WorkReport::getProjectName).filter(p -> p != null && !p.isEmpty()).collect(Collectors.toSet())));
        if (model.getAttribute("wrColors") instanceof Map<?, ?> own) {
            own.forEach((who, color) -> palette.put((String) who, (Integer) color));
        }
        model.addAttribute("wrColors", palette);
        model.addAttribute("assignees", assignees);
        model.addAttribute("wrPeople", people);
        model.addAttribute("currentUser", me);
        model.addAttribute("currentView", PROJECTS);
        // Các tab kia mở ra không kèm bộ lọc nào
        model.addAttribute("currentAssignee", "ALL");
        model.addAttribute("currentProjects", List.of("ALL"));
        model.addAttribute("currentStatus", "ALL");
        model.addAttribute("currentDateFilter", "ALL");
        model.addAttribute("activePage", "work-reports");
    }
}

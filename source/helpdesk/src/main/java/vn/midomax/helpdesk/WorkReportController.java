package vn.midomax.helpdesk;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/work-reports")
public class WorkReportController {

    @Autowired
    private WorkReportService workReportService;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private WorkCommentRepository workCommentRepository;

    @Autowired
    private WorkSubTaskRepository workSubTaskRepository;

    @Autowired
    private ExcelService excelService;

    @Autowired
    private WorkReportBoardAndCalendarViewBuilder viewBuilder;

    @Autowired
    private WorkReportTimelineAndDashboardViewBuilder timelineBuilder;

    @Autowired
    private WorkCommentReactionService reactionService;

    @Autowired
    private WorkBoardColumnService boardColumnService;

    @Autowired
    private WorkProjectAccess projectAccess;

    @Autowired
    private WorkProjectService projectService;

    @Autowired
    private WorkReportSprintPageModel sprintPage;

    @Autowired
    private WorkSprintService sprintService;

    @Autowired
    private WorkMeetingCalendarModel meetingCalendar;

    @Autowired
    private WorkReportPageFrame pageFrame;

    /**
     * Báo cáo công việc lưu người phụ trách / người theo dõi / người tạo bằng "handle" —
     * phần trước dấu @ của email, viết thường (vd "tinnt", "admin", "user2").
     * Tài khoản local có email chính là tên đăng nhập nên không có dấu @, giữ nguyên.
     */
    private static String handleOf(String emailOrLogin) {
        if (emailOrLogin == null) return null;
        String value = emailOrLogin.trim().toLowerCase();
        if (value.isEmpty()) return null;
        int at = value.indexOf('@');
        return at > 0 ? value.substring(0, at) : value;
    }

    /**
     * Handle của người đang đăng nhập. Với tài khoản Microsoft 365,
     * authentication.getName() trả về TÊN HIỂN THỊ (user-name-attribute=name) nên phải
     * lấy email từ claim qua ReporterIdentity, nếu không "Nguyễn Thành Tín" sẽ không bao giờ
     * khớp với "tinnt" đang lưu ở assignee/watchers/created_by.
     */
    static String currentHandle(Authentication authentication) {
        if (authentication == null) return "guest";
        String handle = handleOf(ReporterIdentity.emailOf(authentication));
        if (handle != null) return handle;
        handle = handleOf(authentication.getName());
        return handle != null ? handle : "guest";
    }

    @Autowired
    private EmailService emailService;

    /** Mail chỉ gửi khi giao việc; các sự kiện khác chỉ có chuông. */
    @Autowired
    private WorkMailService workMailService;

    // ===== Chuông thông báo cho báo cáo công việc (chỉ trong app, không email) =====

    /** Số thẻ tối đa trong 1 lần sắp thứ tự trên Bảng (/board/move). */
    private static final int MAX_BOARD_ORDER_IDS = 1000;

    /** Số việc cha mỗi trang ở Danh sách. */
    private static final int LIST_PAGE_SIZE = 50;

    private static final Map<String, String> STATUS_LABELS = Map.of(
            "BACKLOG", "Backlog", "PLANNING", "Lên kế hoạch", "PROGRESS", "Đang thực hiện",
            "TESTING", "Đang kiểm thử", "COMPLETED", "Hoàn thành");

    private String statusLabel(String status) {
        if (status == null) return "";
        return STATUS_LABELS.getOrDefault(status.toUpperCase(), status);
    }

    private String actorOf(Authentication auth) {
        return currentHandle(auth); // cùng luật handle với phần còn lại (tài khoản M365 trả về tên hiển thị)
    }

    /** Tách chuỗi watchers CSV thành tập username sạch. */
    private Set<String> watcherSet(String watchers) {
        Set<String> s = new LinkedHashSet<>();
        if (watchers != null) {
            for (String w : watchers.split(",")) {
                String c = w.trim().toLowerCase();
                if (!c.isEmpty()) s.add(c);
            }
        }
        return s;
    }

    /** Người liên quan một báo cáo: người làm + người tạo + các watcher. */
    private Set<String> relatedOf(WorkReport r) {
        Set<String> s = new LinkedHashSet<>();
        if (r == null) return s;
        if (r.getAssignee() != null) s.add(r.getAssignee());
        if (r.getCreatedBy() != null) s.add(r.getCreatedBy());
        s.addAll(watcherSet(r.getWatchers()));
        return s;
    }

    /** Họ tên để ghi vào nội dung chuông; người nhận / so sánh vẫn dùng tài khoản. */
    private String nameOf(String who) {
        return WorkReportPeopleNames.of(appUserRepository.findAll()).name(who);
    }

    /** Gửi chuông (bấm vào mở đúng công việc reportId) cho danh sách người nhận, bỏ người thao tác và bỏ trùng. Lỗi không làm hỏng nghiệp vụ chính. */
    private void bell(Collection<String> recipients, String actor, String title, String message, Long reportId) {
        Set<String> sent = new HashSet<>();
        for (String r : recipients) {
            if (r == null) continue;
            String c = r.trim().toLowerCase();
            if (c.isEmpty() || c.equals(actor) || !sent.add(c)) continue;
            try {
                emailService.notifyBell(c, title, message, "REPORT", "/work-reports/open/" + reportId);
            } catch (Exception ignored) {
            }
        }
    }

    @GetMapping
    public String showWorkReports(
            @RequestParam(name = "assignee", required = false, defaultValue = "ALL") String assignee,
            jakarta.servlet.http.HttpServletRequest request, // project=A&project=B, xem WorkReportProjectFilter; task=1&task=2, xem WorkReportTaskBoard
            @RequestParam(name = "status", required = false, defaultValue = "ALL") String status,
            // Mặc định xem tất cả ngày (người dùng muốn thấy hết); danh sách vẫn có phân trang.
            @RequestParam(name = "dateFilter", required = false, defaultValue = "ALL") String dateFilter,
            @RequestParam(name = "page", required = false, defaultValue = "1") String pageParam,
            // Không truyền view (vào từ menu, chuông, sau khi lưu) → mở chế độ người dùng đã ghim, chưa ghim thì Bảng
            @RequestParam(name = "view", required = false) String viewParam,
            @CookieValue(name = WorkReportPinnedView.COOKIE, required = false) String pinnedCookie,
            Model model,
            Authentication authentication) {

        String pinnedView = WorkReportPinnedView.valid(pinnedCookie) ? pinnedCookie : null;
        String view = WorkReportPinnedView.resolve(viewParam, pinnedView);
        model.addAttribute("pinnedView", pinnedView);

        String username = currentHandle(authentication);
        boolean isManagerOrIT = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("ROLE_IT") || a.getAuthority().equals("ROLE_MANAGER"));

        // Mọi tài khoản (kể cả Admin) chỉ thấy báo cáo mình tạo / được giao / được tag (+ cây cha/con),
        // áp cho cả danh sách lẫn số liệu thống kê để con số trên đầu trang khớp với những gì thấy.
        List<AppUser> users = appUserRepository.findAll();
        List<WorkReport> scopedReports = allVisible(authentication);
        WorkReportProjectFilter projects = sprintPage.apply(request, username, scopedReports, model); // dự án + sprint
        // Việc Backlog ("để sau") tách hẳn ra tab riêng: mọi chế độ xem, thống kê, bộ đếm bên dưới không thấy chúng.
        List<WorkReport> allReports = WorkReportBacklogViewBuilder.excludeBacklog(scopedReports);
        List<WorkReport> backlogItems = WorkReportBacklogViewBuilder.build(scopedReports, assignee, projects.withoutSprint());
        pageFrame.counters(scopedReports, username, model);
        if ("backlog".equalsIgnoreCase(view)) {
            model.addAttribute("backlogItems", backlogItems);
            model.addAttribute("backlogSprints", sprintPage.backlogChoices(backlogItems, username,
                    WorkReportVisibility.editableIds(scopedReports, username, scopeOf(authentication))));
        }
        // rawReports = allReports (đã áp phạm vi) + bộ lọc assignee/project/status.
        // Lọc trong memory thay vì gọi service lần 2 (getReportsFiltered/getVisibleReportsFiltered
        // cũng chỉ là các stream filter y hệt trên cùng tập gốc) — tránh fetch DB trùng lặp.
        List<WorkReport> rawReports = allReports.stream()
            .filter(r -> "ALL".equalsIgnoreCase(assignee) || assignee == null || assignee.isEmpty()
                    || assignee.equalsIgnoreCase(r.getAssignee()))
            .filter(projects::matches)
            .filter(r -> "ALL".equalsIgnoreCase(status) || status == null || status.isEmpty()
                    || status.equalsIgnoreCase(r.getStatus()))
            .collect(Collectors.toList());

        LocalDate today = LocalDate.now();
        List<WorkReport> reports = rawReports.stream().filter(r -> {
            if ("ALL".equalsIgnoreCase(dateFilter) || dateFilter == null || dateFilter.isEmpty()) return true;
            LocalDateTime dt = r.getStartDate() != null ? r.getStartDate() : r.getCreatedAt();
            if (dt == null) return true;
            LocalDate date = dt.toLocalDate();
            if ("TODAY".equalsIgnoreCase(dateFilter)) {
                return date.isEqual(today);
            } else if ("YESTERDAY".equalsIgnoreCase(dateFilter)) {
                return date.isEqual(today.minusDays(1));
            } else if ("WEEK".equalsIgnoreCase(dateFilter)) {
                return !date.isBefore(today.minusDays(7));
            }
            return true;
        }).collect(Collectors.toList());

        // Statistics
        long total = allReports.size();
        long planning = allReports.stream().filter(r -> "PLANNING".equalsIgnoreCase(r.getStatus())).count();
        long progress = allReports.stream().filter(r -> "PROGRESS".equalsIgnoreCase(r.getStatus())).count();
        long completed = allReports.stream().filter(r -> "COMPLETED".equalsIgnoreCase(r.getStatus())).count();

        // Distinct project names for dropdown
        Set<String> projectNames = allReports.stream()
                .map(WorkReport::getProjectName)
                .filter(p -> p != null && !p.isEmpty())
                .collect(Collectors.toCollection(TreeSet::new));

        // Danh sách tên để giao việc / gõ "@ten": lấy TOÀN BỘ app_users, không lọc theo role,
        // vì báo cáo công việc nay mở cho mọi user nên ai cũng có thể được tag hoặc giao việc con.
        // Không dùng allReports làm nguồn chính vì với user thường nó đã bị lọc theo quyền xem.
        WorkReportPeopleNames people = WorkReportPeopleNames.of(users);
        Set<String> assignees = WorkReportPageFrame.assignees(users, people, allReports);
        if (assignees.isEmpty()) {
            assignees.addAll(Arrays.asList("tin", "trinh", "dinh", "admin"));
        }

        Map<Long, List<WorkSubTask>> subtasksMap = new HashMap<>();
        Map<Long, List<WorkReport>> childReportsMap = new HashMap<>();
        List<WorkReport> parentReports = reports.stream()
                .filter(r -> r.getParentId() == null || r.getParentId() <= 0)
                .sorted(Comparator.comparing(WorkReport::getId).reversed())
                .collect(Collectors.toList());

        // Phân trang khi xem "Tất cả": quyền xem lọc ở tầng Java nên phân trang in-memory
        // trên list đã lọc; chỉ trang hiện tại mới được nạp subtasks + render DOM.
        // WEEK/TODAY/YESTERDAY thường ít record nên hiển thị trọn, không phân trang.
        // page nhận String rồi tự parse để URL gõ tay sai (page=abc) không văng lỗi 400.
        int page;
        try {
            page = Integer.parseInt(pageParam);
        } catch (NumberFormatException e) {
            page = 1;
        }
        final int pageSize = LIST_PAGE_SIZE;
        int totalPages = 1;
        int currentPageNum = 1;
        if ("ALL".equalsIgnoreCase(dateFilter) || dateFilter == null || dateFilter.isEmpty()) {
            totalPages = Math.max(1, (parentReports.size() + pageSize - 1) / pageSize);
            currentPageNum = Math.min(Math.max(page, 1), totalPages);
            int fromIdx = (currentPageNum - 1) * pageSize;
            parentReports = parentReports.subList(fromIdx, Math.min(fromIdx + pageSize, parentReports.size()));
        }
        // Progress/status đã được recalc ở mọi write-path nên dữ liệu từ list là hiện hành,
        // không recalc/reload từng báo cáo ở GET nữa. Subtasks nạp 1 query cho cả trang.
        List<Long> parentIds = parentReports.stream().map(WorkReport::getId).collect(Collectors.toList());
        Map<Long, List<WorkSubTask>> batchSubTasks = workReportService.getSubTasksByReportIds(parentIds);
        for (WorkReport r : parentReports) {
            subtasksMap.put(r.getId(), batchSubTasks.getOrDefault(r.getId(), Collections.emptyList()));
            childReportsMap.put(r.getId(), allReports.stream()
                    .filter(c -> c.getParentId() != null && c.getParentId() > 0 && r.getId().equals(c.getParentId()))
                    .sorted(Comparator.comparing(WorkReport::getId))
                    .collect(Collectors.toList()));
        }

        Map<String, List<WorkReport>> reportsByProjectMap = parentReports.stream()
                .collect(Collectors.groupingBy(
                        r -> (r.getProjectName() == null || r.getProjectName().trim().isEmpty()) ? "Dự án chung" : r.getProjectName().trim(),
                        TreeMap::new,
                        Collectors.toList()
                ));

        // Chế độ xem kiểu Trello: Bảng (kéo-thả) và Lịch (FullCalendar). Cả hai dùng rawReports — đã áp quyền
        // xem + lọc người/dự án/trạng thái; bộ lọc ngày do builder tự áp theo đặc thù từng chế độ.
        model.addAttribute("boardTaskIds", List.of());
        if ("board".equalsIgnoreCase(view)) {
            String[] taskParams = request.getParameterValues("task");
            List<WorkReport> picked = WorkReportTaskBoard.pick(allReports, taskParams);
            if (taskParams != null && picked.size() < Arrays.stream(taskParams).filter(t -> !t.isBlank()).distinct().count()) {
                model.addAttribute("openTaskError", "Có công việc bạn chọn không còn trên Bảng (đã xoá, đưa vào Backlog hoặc bạn không còn quyền xem).");
            }
            WorkReport boardTask = picked.size() == 1 ? picked.get(0) : null; // từ 2 việc: chỉ hiện các việc cha
            List<WorkReport> boardReports = picked.isEmpty() ? rawReports
                    : rawReports.stream().filter(picked::contains).collect(Collectors.toList());
            model.addAttribute("boardTaskIds", picked.stream().map(WorkReport::getId).collect(Collectors.toList()));
            List<WorkReportBoardAndCalendarViewBuilder.BoardColumn> columns = boardTask == null
                    ? viewBuilder.buildBoard(boardReports, dateFilter, today, boardColumnService.list())
                    : viewBuilder.buildTaskBoard(boardTask, WorkReportTaskBoard.cards(boardTask, allReports, assignee),
                            today, boardColumnService.list());
            if (boardTask != null) {
                model.addAttribute("boardTask", boardTask);
                model.addAttribute("boardTaskParent", WorkReportTaskBoard.find(allReports, String.valueOf(boardTask.getParentId())));
                model.addAttribute("boardTaskCanAdd", !boardTask.getOwnerConfirmed()
                        && editableIds(authentication).contains(boardTask.getId()));
            }
            model.addAttribute("boardTaskOptions", WorkReportTaskBoard.options(allReports, projects));
            List<Long> cardIds = columns.stream().flatMap(c -> c.getCards().stream())
                    .map(WorkReport::getId).collect(Collectors.toList());
            model.addAttribute("boardColumns", columns);
            model.addAttribute("boardChildTallies", viewBuilder.childTallies(allReports));
            model.addAttribute("boardChecklistTallies",
                    viewBuilder.checklistTallies(workReportService.getSubTasksByReportIds(cardIds)));
        } else if ("calendar".equalsIgnoreCase(view)) {
            model.addAttribute("calendarEvents", viewBuilder.buildCalendarEvents(rawReports,
                    r -> !r.deadlineLockedFor(username, isSystemAdmin(authentication))));
            meetingCalendar.apply(username, projects.names(), people, model);
        } else if ("timeline".equalsIgnoreCase(view)) {
            // Cùng tập việc cha với chế độ Bảng (việc dở luôn hiện, việc xong theo bộ lọc ngày)
            List<WorkReport> timelineParents = viewBuilder.buildBoard(rawReports, dateFilter, today).stream()
                    .flatMap(c -> c.getCards().stream()).collect(Collectors.toList());
            model.addAttribute("timeline", timelineBuilder.buildTimeline(timelineParents, allReports, today));
        } else if ("dashboard".equalsIgnoreCase(view)) {
            // Dashboard tính cả việc con, theo bộ lọc người / dự án / trạng thái đang chọn
            model.addAllAttributes(timelineBuilder.dashboardModel(rawReports, people));
        }
        model.addAttribute("wrColors", timelineBuilder.colorMap(assignees, projectNames));

        model.addAttribute("reports", parentReports);
        model.addAttribute("reportsByProjectMap", reportsByProjectMap);
        model.addAttribute("projectProgress", timelineBuilder.projectProgress(allReports));
        model.addAttribute("reviewLabels", boardColumnService.reviewLabels()); // nhãn đánh giá: fragments/work-report-review-tag
        model.addAttribute("subtasksMap", subtasksMap);
        model.addAttribute("childReportsMap", childReportsMap);
        model.addAttribute("totalCount", total);
        model.addAttribute("planningCount", planning);
        model.addAttribute("progressCount", progress);
        model.addAttribute("completedCount", completed);
        model.addAttribute("projectNames", projectNames);
        model.addAttribute("assignees", assignees);
        model.addAttribute("wrPeople", people); // tài khoản → họ tên + chữ cái avatar
        model.addAttribute("allUsers", users);
        model.addAttribute("currentAssignee", assignee);
        model.addAttribute("currentProjects", projects.linkValues()); // ["ALL"] khi không lọc
        model.addAttribute("pickedProjects", projects.names());
        model.addAttribute("currentStatus", status);
        model.addAttribute("currentDateFilter", dateFilter);
        model.addAttribute("currentPageNum", currentPageNum);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("currentView", view);
        model.addAttribute("activePage", "work-reports");
        model.addAttribute("isAdmin", isManagerOrIT);
        model.addAttribute("currentUser", username);
        model.addAttribute("systemAdmin", isSystemAdmin(authentication));
        model.addAttribute("projectScope", scopeOf(authentication)); // PO / Scrum Master giao lại được việc của dự án

        return "work-reports";
    }

    /**
     * Link tới đúng một công việc (khung "việc đang giao cho bạn", chuông): chuyển về trang Danh sách chứa nó
     * — việc Backlog thì về tab Backlog — rồi work-report-open-task-from-link.js tô sáng và mở chi tiết.
     */
    @GetMapping("/open/{id}")
    public String openTask(@PathVariable("id") Long id, Authentication authentication,
                           RedirectAttributes redirectAttributes) {
        List<WorkReport> scoped = allVisible(authentication);
        WorkReport target = scoped.stream().filter(r -> r.getId().equals(id)).findFirst().orElse(null);
        if (target == null) {
            // Chuông cũ của việc đã xoá, hoặc việc không còn giao cho mình
            redirectAttributes.addFlashAttribute("openTaskError",
                    "Công việc #" + id + " không còn tồn tại hoặc bạn không còn quyền xem.");
            return "redirect:/work-reports";
        }
        WorkReport root = WorkReportPersonalTaskList.rootOf(target, scoped);
        String place = root.isBacklog() ? "view=backlog" : "view=list&page="
                + WorkReportPersonalTaskList.listPageOf(root.getId(), WorkReportBacklogViewBuilder.excludeBacklog(scoped), LIST_PAGE_SIZE);
        return "redirect:/work-reports?" + place + "&open=" + id + "&root=" + root.getId();
    }

    /**
     * Gợi ý tìm việc (tối đa 10) cho ô #wrSearch — tìm trên TOÀN BỘ việc user được xem (cha, con, Backlog),
     * không chỉ trang đang hiển thị. Cùng phạm vi với trang danh sách: Admin/IT/Manager xem tất cả,
     * người thường chỉ việc liên quan tới mình, rồi lọc thêm theo nhóm chuyên môn.
     * Thứ tự: khớp đúng #mã → khớp tên việc → khớp chỗ khác; trong mỗi nhóm việc mới nhất trước.
     */
    @GetMapping("/api/suggest")
    @ResponseBody
    public Map<String, Object> suggest(@RequestParam(name = "q", required = false) String q,
                                       Authentication authentication) {
        String query = SearchSuggestionResponse.clean(q);
        if (query.isEmpty() || authentication == null) return SearchSuggestionResponse.empty();
        List<WorkReport> scoped = allVisible(authentication);

        String idPart = query.startsWith("#") ? query.substring(1).trim() : query;
        Long exactId = null;
        if (idPart.matches("\\d{1,18}")) exactId = Long.parseLong(idPart);
        final Long wantedId = exactId;
        // Ghi chú: bỏ "#" đầu để "#123" vẫn khớp được chữ "123" trong tên/nhật ký
        final String text = idPart;
        WorkReportPeopleNames people = WorkReportPeopleNames.of(appUserRepository.findAll());

        java.util.function.ToIntFunction<WorkReport> rank = r -> {
            if (wantedId != null && wantedId.equals(r.getId())) return 0;
            if (SearchSuggestionResponse.matches(text, r.getTaskTitle())) return 1;
            if (SearchSuggestionResponse.matches(text, r.getDailyReport(), r.getAssignee(), people.name(r.getAssignee()), r.getProjectName())) return 2;
            return -1;
        };
        List<WorkReport> sorted = scoped.stream()
                .filter(r -> r.getId() != null && rank.applyAsInt(r) >= 0)
                .sorted(Comparator.<WorkReport>comparingInt(rank::applyAsInt)
                        .thenComparing(WorkReport::getId, Comparator.reverseOrder()))
                .limit(SearchSuggestionResponse.LIMIT + 1L)
                .collect(Collectors.toList());
        return SearchSuggestionResponse.of(sorted, r -> {
            StringBuilder sub = new StringBuilder("#").append(r.getId());
            if (r.getProjectName() != null && !r.getProjectName().isBlank()) sub.append(" · ").append(r.getProjectName());
            if (r.getAssignee() != null && !r.getAssignee().isBlank()) sub.append(" · ").append(people.name(r.getAssignee()));
            if (r.getParentId() != null && r.getParentId() > 0) sub.append(" · việc con");
            return new SearchSuggestionResponse.Item(r.getId(), r.getTaskTitle(), sub.toString(), statusLabel(r.getStatus()), null);
        });
    }

    /**
     * Gợi ý người cho ô gõ "@tên" (Tribute) — tối đa 10, cùng nguồn danh sách người với trang
     * (handle = phần trước @ của email, mọi tài khoản), khớp không dấu theo handle / họ tên / email.
     * Trả mảng [{key: tên hiển thị, value: handle}]; q rỗng trả 10 người đầu theo handle.
     */
    @GetMapping("/api/suggest-people")
    @ResponseBody
    public List<Map<String, String>> suggestPeople(@RequestParam(name = "q", required = false) String q,
                                                   Authentication authentication) {
        if (authentication == null) return List.of();
        String query = SearchSuggestionResponse.clean(q);
        String folded = SearchSuggestionResponse.fold(query);
        Map<String, AppUser> byHandle = new TreeMap<>();
        for (AppUser u : appUserRepository.findAll()) {
            String handle = handleOf(u.getEmail());
            if (handle == null || byHandle.containsKey(handle)) continue;
            if (!query.isEmpty() && !SearchSuggestionResponse.matches(query, handle, u.getFullName(), u.getEmail())) continue;
            byHandle.put(handle, u);
        }
        return byHandle.entrySet().stream()
                .sorted(Comparator.comparing((Map.Entry<String, AppUser> e) -> !e.getKey().startsWith(folded))
                        .thenComparing(Map.Entry::getKey))
                .limit(SearchSuggestionResponse.LIMIT)
                .map(e -> {
                    String name = e.getValue().getFullName();
                    Map<String, String> m = new LinkedHashMap<>();
                    m.put("key", name == null || name.isBlank() ? e.getKey() : name.trim());
                    m.put("value", e.getKey());
                    return m;
                })
                .collect(Collectors.toList());
    }

    /**
     * Fragment các hàng việc con của 1 báo cáo — tải lazy khi user mở cây lần đầu
     * (trang danh sách không render sẵn hàng con nữa để giảm DOM).
     * Quyền: assertCanAccessReport chốt quyền xem báo cáo cha; danh sách con
     * cũng lọc qua visibleOnly để không lộ việc con không liên quan tới user.
     */
    @GetMapping("/{id}/subtasks-fragment")
    public String subtasksFragment(@PathVariable("id") Long id, Model model, Authentication authentication) {
        WorkReport r = assertCanAccessReport(id, authentication);
        boolean isManagerOrIT = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("ROLE_IT") || a.getAuthority().equals("ROLE_MANAGER"));
        List<AppUser> users = appUserRepository.findAll();
        List<WorkReport> childReports = visibleOnly(workReportService.getChildReports(id), authentication);

        // Danh sách tên cho dropdown đổi người phụ trách — cùng nguồn với trang danh sách.
        WorkReportPeopleNames people = WorkReportPeopleNames.of(users);
        Set<String> assignees = new TreeSet<>(people.byName());
        users.forEach(u -> {
            String handle = handleOf(u.getEmail());
            if (handle != null) {
                assignees.add(handle);
            }
        });
        if (assignees.isEmpty()) {
            assignees.addAll(Arrays.asList("tin", "trinh", "dinh", "admin"));
        }

        model.addAttribute("r", r);
        model.addAttribute("childReports", childReports);
        model.addAttribute("subtasks", workReportService.getSubTasks(id));
        model.addAttribute("assignees", assignees);
        model.addAttribute("wrPeople", people); // tài khoản → họ tên + chữ cái avatar
        model.addAttribute("isAdmin", isManagerOrIT);
        model.addAttribute("currentUser", currentHandle(authentication));
        model.addAttribute("systemAdmin", isSystemAdmin(authentication));
        return "fragments/work-report-subtask-rows :: subtaskRows";
    }

    /** Xuất báo cáo công việc ra Excel (theo đúng bộ lọc đang chọn). */
    @GetMapping("/export")
    public org.springframework.http.ResponseEntity<org.springframework.core.io.InputStreamResource> exportExcel(
            @RequestParam(name = "assignee", required = false, defaultValue = "ALL") String assignee,
            jakarta.servlet.http.HttpServletRequest request, // project=A&project=B, sprint=1, xem WorkReportProjectFilter
            @RequestParam(name = "status", required = false, defaultValue = "ALL") String status,
            @RequestParam(name = "dateFilter", required = false, defaultValue = "ALL") String dateFilter,
            Authentication authentication) throws java.io.IOException {

        WorkReportProjectFilter projects = sprintPage.filter(request, currentHandle(authentication), () -> allVisible(authentication));
        // Xuất Excel cũng theo đúng quyền xem như trang danh sách
        // Bỏ việc Backlog ("để sau") như trên trang — tránh bị chấm "Quá hạn" trong file xuất
        List<WorkReport> filtered = applyDateFilter(WorkReportBacklogViewBuilder.excludeBacklog(
                visibleOnly(workReportService.getReportsFiltered(assignee, "ALL", status), authentication)),
                dateFilter).stream().filter(projects::matches).collect(Collectors.toList());

        java.io.ByteArrayInputStream in = excelService.exportWorkReportsToExcel(filtered, boardColumnService.reviewLabels());

        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.add("Content-Disposition", "attachment; filename=BaoCaoCongViec.xlsx");

        return org.springframework.http.ResponseEntity
                .ok()
                .headers(headers)
                .contentType(org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(new org.springframework.core.io.InputStreamResource(in));
    }

    /**
     * Báo cáo mình được thấy — luật chung ở WorkReportVisibility (người tạo / được giao / được tag /
     * thành viên dự án, áp cho mọi vai trò, kể cả Admin). Luôn tính trên toàn bộ báo cáo để biết cây cha/con,
     * rồi giữ lại các mục của danh sách đầu vào nằm trong phạm vi đó.
     */
    private List<WorkReport> visibleOnly(List<WorkReport> reports, Authentication auth) {
        if (reports == null || reports.isEmpty()) return reports;
        if (auth == null) return new ArrayList<>();
        Set<Long> ids = WorkReportVisibility.visibleIds(workReportService.getAllReports(), currentHandle(auth), scopeOf(auth));
        return reports.stream().filter(r -> ids.contains(r.getId())).collect(Collectors.toList());
    }

    /** Toàn bộ báo cáo mình được thấy (1 lần nạp DB). */
    private List<WorkReport> allVisible(Authentication auth) {
        return auth == null ? new ArrayList<>()
                : WorkReportVisibility.filter(workReportService.getAllReports(), currentHandle(auth), scopeOf(auth));
    }

    /** Dự án mình tham gia (nạp một lần cho cả request). */
    private WorkProjectAccess.Scope scopeOf(Authentication auth) {
        return projectAccess.scopeOf(currentHandle(auth));
    }

    /**
     * Đổi người phụ trách của việc CHA: người tạo, Admin, hoặc PO / Scrum Master của dự án.
     * Việc con thì ai sửa được việc cũng giao lại được. Quyền sửa việc phải được kiểm riêng.
     */
    private boolean canReassign(WorkReport target, Authentication auth) {
        if (target.getParentId() != null && target.getParentId() > 0) return true;
        return ownsOrManages(target, auth);
    }

    /** Người tạo việc, Admin, hoặc PO / Scrum Master của dự án mà việc đang thuộc về. */
    private boolean ownsOrManages(WorkReport r, Authentication auth) {
        return currentHandle(auth).equalsIgnoreCase(r.getCreatedBy()) || isSystemAdmin(auth)
                || scopeOf(auth).canManage(r.getProjectName());
    }

    /**
     * Chuyển việc cha vào / ra một dự án đã lập là đổi người được xem và sửa nó, nên cần quyền như đổi người phụ trách —
     * nếu không, người theo dõi tự lập dự án rồi kéo việc của người khác về đó. Trả câu giải thích, null = được đổi.
     * Việc con không xét: quyền luôn tính theo tên dự án ở việc cha gốc.
     */
    private String projectChangeError(WorkReport r, String newName, Authentication auth) {
        if (newName == null || newName.isBlank() || WorkProject.keyOf(newName).equals(WorkProject.keyOf(r.getProjectName()))) return null;
        boolean root = r.getParentId() == null || r.getParentId() <= 0 || workReportService.getReportById(r.getParentId()) == null;
        if (!root || ownsOrManages(r, auth)) return null;
        return projectService.findByName(r.getProjectName()) == null && projectService.findByName(newName) == null ? null
                : "chỉ người tạo việc, Product Owner / Scrum Master của dự án hoặc Admin mới chuyển được việc sang dự án khác.";
    }

    /**
     * Chốt quyền cho các endpoint nhận thẳng ID báo cáo. Danh sách và /detail đã lọc
     * đúng phạm vi, nhưng nếu các endpoint còn lại không kiểm tra thì gọi thẳng API
     * là đọc/sửa/xoá được báo cáo của người khác — giao diện lọc đẹp cũng vô nghĩa.
     * Dùng chung đúng luật với visibleOnly để hai bên không lệch nhau.
     */
    private WorkReport assertCanAccessReport(Long reportId, Authentication auth) {
        WorkReport r = reportId == null ? null : workReportService.getReportById(reportId);
        if (r == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy công việc.");
        }
        if (visibleOnly(List.of(r), auth).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Bạn không có quyền với công việc này.");
        }
        return r;
    }

    /**
     * Quyền SỬA: như quyền xem nhưng không tính các việc cha chỉ hiện làm ngữ cảnh.
     * Người chỉ làm việc con được xem + bình luận việc cha, không đổi trạng thái / tag / thêm việc vào đó.
     */
    private WorkReport assertCanEditReport(Long reportId, Authentication auth) {
        WorkReport r = assertCanAccessReport(reportId, auth);
        if (!editableIds(auth).contains(r.getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Bạn chỉ được xem và bình luận việc này, không được sửa.");
        }
        return r;
    }

    private static boolean isSystemAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    static final String DEADLINE_LOCKED = "Hạn chót đã được đặt — chỉ người tạo việc mới được đổi.";

    static final String CHILD_DEADLINE_LOCKED = "Việc con bên dưới đã có hạn chót do người khác đặt — chỉ người tạo việc mới được đặt hạn cho việc cha này.";

    /** Lý do không được đổi hạn chót như yêu cầu, hoặc null nếu được (gửi lại đúng hạn cũ thì không tính là đổi). */
    private String deadlineChangeError(WorkReport r, String dueDateStr, Authentication auth) {
        if (dueDateStr == null) return null;
        String current = r.getDueDate() == null ? "" : r.getDueDate().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        if (current.equals(dueDateStr.trim())) return null;
        String me = currentHandle(auth);
        boolean admin = isSystemAdmin(auth);
        if (r.deadlineLockedFor(me, admin)) return DEADLINE_LOCKED;
        // Hạn việc cha đè lên hạn việc con → đặt hạn cho việc cha cũng là dời hạn đã khoá của việc con.
        boolean creator = r.getCreatedBy() != null && r.getCreatedBy().trim().equalsIgnoreCase(me);
        return !creator && !admin && hasLockedDescendant(r.getId(), me, 0) ? CHILD_DEADLINE_LOCKED : null;
    }

    private boolean hasLockedDescendant(Long parentId, String me, int depth) {
        return depth < 50 && workReportService.getChildReports(parentId).stream()
                .anyMatch(k -> k.deadlineLockedFor(me, false)
                        // việc con đã có hạn riêng thì cháu ăn theo nó, không bị hạn việc cha này đè
                        || (k.getDueDate() == null && hasLockedDescendant(k.getId(), me, depth + 1)));
    }

    private Set<Long> editableIds(Authentication auth) {
        return auth == null ? Set.of()
                : WorkReportVisibility.editableIds(workReportService.getAllReports(), currentHandle(auth), scopeOf(auth));
    }

    /** Sửa checklist của báo cáo — truy ngược lên báo cáo chứa nó rồi xét quyền sửa. */
    private void assertCanAccessSubTask(Long subTaskId, Authentication auth) {
        WorkSubTask st = subTaskId == null ? null : workSubTaskRepository.findById(subTaskId).orElse(null);
        if (st == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy việc con.");
        }
        assertCanEditReport(st.getWorkReportId(), auth);
    }

    /** Lọc danh sách theo khoảng thời gian (ALL / TODAY / YESTERDAY / WEEK). */
    private List<WorkReport> applyDateFilter(List<WorkReport> list, String dateFilter) {
        LocalDate today = LocalDate.now();
        return list.stream().filter(r -> {
            if ("ALL".equalsIgnoreCase(dateFilter) || dateFilter == null || dateFilter.isEmpty()) return true;
            LocalDateTime dt = r.getStartDate() != null ? r.getStartDate() : r.getCreatedAt();
            if (dt == null) return true;
            LocalDate date = dt.toLocalDate();
            if ("TODAY".equalsIgnoreCase(dateFilter)) {
                return date.isEqual(today);
            } else if ("YESTERDAY".equalsIgnoreCase(dateFilter)) {
                return date.isEqual(today.minusDays(1));
            } else if ("WEEK".equalsIgnoreCase(dateFilter)) {
                return !date.isBefore(today.minusDays(7));
            }
            return true;
        }).collect(Collectors.toList());
    }

    @PostMapping("/create")
    public String createReport(
            @RequestParam(value = "parentId", required = false) String parentIdStr,
            @RequestParam(value = "projectName", required = false, defaultValue = "Dự án chung") String projectName,
            @RequestParam(value = "taskTitle", required = false, defaultValue = "Nhiệm vụ mới") String taskTitle,
            @RequestParam(value = "assignee", required = false) String assignee,
            @RequestParam(value = "watchers", required = false) String watchersStr,
            @RequestParam(value = "status", required = false, defaultValue = "PLANNING") String status,
            @RequestParam(value = "progressPercentage", required = false, defaultValue = "0") String progressPercentageStr,
            @RequestParam(value = "dueDateStr", required = false) String dueDateStr,
            @RequestParam(value = "dailyReport", required = false) String dailyReport,
            @RequestParam(value = "sprintId", required = false) Long sprintId,
            RedirectAttributes redirectAttributes,
            Authentication authentication) {

        if (projectName == null || projectName.trim().isEmpty()) projectName = "Dự án chung";
        if (taskTitle == null || taskTitle.trim().isEmpty()) taskTitle = "Nhiệm vụ mới";
        // Không chọn người làm thì giao cho chính người tạo — không gán cho người không liên quan
        // (trước đây mặc định "tin", làm người đó thấy cả báo cáo người khác tạo).
        if (assignee == null || assignee.trim().isEmpty()) assignee = currentHandle(authentication);
        if (status == null || status.trim().isEmpty()) status = "PLANNING";

        Long parentId = null;
        if (parentIdStr != null && !parentIdStr.trim().isEmpty() && !parentIdStr.trim().equalsIgnoreCase("null")) {
            try {
                parentId = Long.parseLong(parentIdStr.trim());
            } catch (Exception e) {
                // ignore
            }
        }
        // Tạo việc con dưới báo cáo của người khác = tự gắn mình vào cây đó → phải có quyền với báo cáo cha
        if (parentId != null && parentId > 0) assertCanEditReport(parentId, authentication);

        int progressPercentage = 0;
        if (progressPercentageStr != null && !progressPercentageStr.trim().isEmpty()) {
            try {
                progressPercentage = Integer.parseInt(progressPercentageStr.trim());
            } catch (Exception e) {
                progressPercentage = 0;
            }
        }

        WorkReport report = new WorkReport();
        if (parentId != null && parentId > 0) {
            report.setParentId(parentId);
        } else {
            report.setParentId(null);
        }
        report.setProjectName(projectName.trim());
        report.setTaskTitle(taskTitle.trim());
        report.setAssignee(assignee.trim().toLowerCase());
        report.setCreatedBy(currentHandle(authentication));
        report.assignedBy(currentHandle(authentication));
        if (watchersStr != null && !watchersStr.trim().isEmpty()) {
            report.setWatchers(watchersStr.trim());
        }
        report.setStatus(status.trim().toUpperCase());
        report.setProgressPercentage(progressPercentage);
        report.setDailyReport(dailyReport != null ? dailyReport.trim() : "");
        report.setStartDate(LocalDateTime.now());

        if (dueDateStr != null && !dueDateStr.trim().isEmpty()) {
            try {
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
                report.setDueDate(LocalDateTime.parse(dueDateStr.trim(), formatter));
            } catch (Exception e) {
                try {
                    report.setDueDate(LocalDate.parse(dueDateStr.trim()).atTime(23, 59));
                } catch (Exception ex) {
                    // ignore
                }
            }
        }

        WorkReport saved = sprintId == null ? workReportService.saveReport(report)
                : sprintService.saveInSprintIfPossible(report, sprintId, currentHandle(authentication));
        System.out.println(">>> [DB SUCCESS] Đã lưu công việc mới vào Database: ID=" + saved.getId() + ", Title=" + saved.getTaskTitle() + ", Status=" + saved.getStatus());

        // Chuông cho người được giao (nếu không phải tự giao cho mình)
        bell(List.of(saved.getAssignee() == null ? "" : saved.getAssignee()), actorOf(authentication),
                "📋 Bạn được giao việc mới: " + saved.getTaskTitle(),
                (saved.getProjectName() != null && !saved.getProjectName().isEmpty()
                        ? "Dự án " + saved.getProjectName() + " — " : "")
                        + "giao bởi " + nameOf(saved.getCreatedBy()), saved.getId());
        workMailService.taskAssigned(saved, actorOf(authentication));

        // Việc con không báo: ai xem được việc cha thì đã xem được nó
        redirectAttributes.addFlashAttribute("successMessage", "Đã tạo nhiệm vụ thành công!" + (saved.getParentId() != null ? ""
                : projectService.outsiderNote(List.of(saved.getProjectName()), currentHandle(authentication))));
        return "redirect:/work-reports";
    }

    @PostMapping("/update")
    public String updateReport(
            @RequestParam("id") Long id,
            @RequestParam(value = "taskTitle", required = false) String taskTitle,
            @RequestParam(value = "projectName", required = false) String projectName,
            @RequestParam(value = "assignee", required = false) String assignee,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "progressPercentage", required = false) String progressPercentageStr,
            @RequestParam(value = "watchers", required = false) String watchers,
            @RequestParam(value = "dueDateStr", required = false) String dueDateStr,
            @RequestParam(value = "dailyReport", required = false) String dailyReport,
            @RequestParam(value = "delayReason", required = false) String delayReason,
            RedirectAttributes redirectAttributes,
            Authentication authentication) {
        WorkReport target = workReportService.getReportById(id);
        if (target != null && !canReassign(target, authentication)) assignee = target.getAssignee(); // giữ người phụ trách cũ
        Integer progressPercentage = null;
        if (progressPercentageStr != null && !progressPercentageStr.trim().isEmpty()) {
            try {
                progressPercentage = Integer.parseInt(progressPercentageStr.trim());
            } catch (Exception e) {}
        }
        // Ghi lại trạng thái CŨ trước khi cập nhật để biết cái gì thay đổi mà báo chuông
        WorkReport before = assertCanEditReport(id, authentication);
        String deadlineError = deadlineChangeError(before, dueDateStr, authentication);
        if (deadlineError != null) dueDateStr = null; // giữ hạn cũ, các mục khác vẫn lưu
        String projectError = projectChangeError(before, projectName, authentication);
        if (projectError != null) projectName = null; // giữ dự án cũ, các mục khác vẫn lưu
        boolean projectChanged = before.getParentId() == null && projectName != null && !projectName.isBlank()
                && !WorkProject.keyOf(projectName).equals(WorkProject.keyOf(before.getProjectName()));
        String oldAssignee = before != null ? before.getAssignee() : null;
        String oldStatus = before != null ? before.getStatus() : null;
        Set<String> oldWatchers = before != null ? watcherSet(before.getWatchers()) : new HashSet<>();
        String creator = before != null ? before.getCreatedBy() : null;
        String reportTitle = before != null && before.getTaskTitle() != null ? before.getTaskTitle() : ("#" + id);

        workReportService.updateFullReport(id, taskTitle, projectName, assignee, status, progressPercentage, dailyReport, watchers, dueDateStr, delayReason);

        notifyReportChanges(authentication, id, reportTitle, creator,
                oldAssignee, assignee, oldStatus, status, oldWatchers, watchers);

        redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật công việc thành công!"
                + (deadlineError != null ? " Riêng hạn chót giữ nguyên: " + deadlineError : "")
                + (projectError != null ? " Riêng dự án giữ nguyên: " + projectError : "")
                + (projectChanged ? projectService.outsiderNote(List.of(projectName), currentHandle(authentication)) : ""));
        return "redirect:/work-reports";
    }

    /** Bắn chuông cho các thay đổi của một báo cáo: giao việc mới, gắn watcher mới, đổi trạng thái. */
    private void notifyReportChanges(Authentication authentication, Long reportId, String reportTitle, String creator,
                                     String oldAssignee, String newAssignee,
                                     String oldStatus, String newStatus,
                                     Set<String> oldWatchers, String newWatchersRaw) {
        String actor = actorOf(authentication);

        // Đổi người phụ trách -> người mới phải bấm nhận việc (tự nhận về mình thì thôi)
        WorkReport saved = newAssignee == null ? null : workReportService.getReportById(reportId);
        if (saved != null && !Objects.toString(saved.getAssignee(), "").trim()
                .equalsIgnoreCase(Objects.toString(oldAssignee, "").trim())) {
            saved.assignedBy(actor);
            workReportService.saveReport(saved);
            // "dev02" đổi thành "dev02@midomax.vn" vẫn là một người: không gửi lại
            if (!WorkReportPeopleNames.handleOf(saved.getAssignee()).equals(WorkReportPeopleNames.handleOf(oldAssignee))) {
                workMailService.taskAssigned(saved, actor);
            }
        }

        // 1. Đổi người làm -> báo người được giao mới
        if (newAssignee != null && !newAssignee.isBlank()
                && (oldAssignee == null || !newAssignee.trim().equalsIgnoreCase(oldAssignee.trim()))) {
            bell(List.of(newAssignee), actor,
                    "📋 Bạn được giao việc: " + reportTitle,
                    "Chuyển giao bởi " + (actor.isEmpty() ? "hệ thống" : nameOf(actor)), reportId);
        }

        // 2. Watcher mới được gắn -> báo từng người mới
        if (newWatchersRaw != null) {
            Set<String> added = watcherSet(newWatchersRaw);
            added.removeAll(oldWatchers);
            bell(added, actor,
                    "👀 Bạn được gắn theo dõi: " + reportTitle,
                    (actor.isEmpty() ? "Bạn" : nameOf(actor)) + " đã thêm bạn vào danh sách theo dõi công việc này", reportId);
        }

        // 3. Đổi trạng thái -> báo người tạo + người làm + watchers cũ
        if (newStatus != null && !newStatus.isBlank() && oldStatus != null
                && !newStatus.trim().equalsIgnoreCase(oldStatus.trim())) {
            Set<String> recipients = new LinkedHashSet<>();
            if (creator != null) recipients.add(creator);
            if (oldAssignee != null) recipients.add(oldAssignee);
            recipients.addAll(oldWatchers);
            bell(recipients, actor,
                    "🔄 " + reportTitle + " → " + statusLabel(newStatus),
                    (actor.isEmpty() ? "Hệ thống" : nameOf(actor)) + " đã chuyển trạng thái từ "
                            + statusLabel(oldStatus) + " sang " + statusLabel(newStatus), reportId);
        }
    }

    @PostMapping("/update-inline")
    @ResponseBody
    public String updateInline(
            @RequestParam("id") Long id,
            @RequestParam(value = "progress", required = false) String progressStr,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "priority", required = false) String priority,
            @RequestParam(value = "assignee", required = false) String assignee,
            @RequestParam(value = "dailyReport", required = false) String dailyReport,
            @RequestParam(value = "watchers", required = false) String watchers,
            @RequestParam(value = "dueDate", required = false) String dueDateStr,
            @RequestParam(value = "delayReason", required = false) String delayReason,
            Authentication authentication) {
        // Chốt quyền đặt NGOÀI try: nếu để trong, exception bị nuốt thành "error"
        // và người gọi không phân biệt được "không có quyền" với "lỗi hệ thống".
        WorkReport editing = assertCanEditReport(id, authentication);
        String deadlineError = deadlineChangeError(editing, dueDateStr, authentication);
        if (deadlineError != null) return "error: " + deadlineError;
        try {
            if (assignee != null && !canReassign(editing, authentication)) assignee = null; // giữ người phụ trách cũ
            Integer progress = null;
            if (progressStr != null && !progressStr.trim().isEmpty()) {
                try {
                    progress = Integer.parseInt(progressStr.trim());
                } catch (Exception e) {}
            }

            WorkReport before = workReportService.getReportById(id);
            String oldAssignee = before != null ? before.getAssignee() : null;
            String oldStatus = before != null ? before.getStatus() : null;
            Set<String> oldWatchers = before != null ? watcherSet(before.getWatchers()) : new HashSet<>();
            String creator = before != null ? before.getCreatedBy() : null;
            String reportTitle = before != null && before.getTaskTitle() != null ? before.getTaskTitle() : ("#" + id);

            if (progress != null || dailyReport != null || (delayReason != null && !delayReason.trim().isEmpty())) {
                workReportService.updateProgressAndReport(id, progress, status, dailyReport, watchers, delayReason);
            }
            if (priority != null || assignee != null || dueDateStr != null || (status != null && progress == null)) {
                workReportService.updateInline(id, status, priority, assignee, watchers, dueDateStr, delayReason);
            }

            notifyReportChanges(authentication, id, reportTitle, creator,
                    oldAssignee, assignee, oldStatus, status, oldWatchers, watchers);
            return "success";
        } catch (IllegalStateException e) {
            // Lỗi nghiệp vụ (vd: còn việc con chưa xong) — trả nguyên văn để UI hiện lý do,
            // thay vì báo "Lỗi khi cập nhật" chung chung khiến người dùng không biết sửa gì.
            return "error: " + e.getMessage();
        } catch (Exception e) {
            return "error";
        }
    }

    // Chỉ nhận POST: giao diện vốn đã submit bằng form POST, còn để hở GET thì
    // trình duyệt/antivirus prefetch trúng link là xoá mất báo cáo.
    @PostMapping("/delete/{id}")
    public String deleteReport(@PathVariable("id") Long id, Authentication authentication,
                               RedirectAttributes redirectAttributes) {
        WorkReport target = assertCanAccessReport(id, authentication);
        // Chỉ người tạo mới được xoá. Người được giao việc / người theo dõi thì không,
        // kể cả khi họ tự gọi thẳng URL này.
        String owner = target.getCreatedBy();
        if (owner == null || owner.trim().isEmpty()
                || !owner.trim().equalsIgnoreCase(currentHandle(authentication))) {
            redirectAttributes.addFlashAttribute("errorMessage",
                    "Chỉ người tạo báo cáo mới được xoá hạng mục này!");
            return "redirect:/work-reports";
        }
        workReportService.deleteReport(id);
        redirectAttributes.addFlashAttribute("successMessage", "Đã xóa hạng mục báo cáo thành công!");
        return "redirect:/work-reports";
    }

    @PostMapping("/subtasks/add")
    @ResponseBody
    public WorkSubTask addSubTask(
            @RequestParam("workReportId") Long workReportId,
            @RequestParam("title") String title,
            @RequestParam(value = "assignee", required = false, defaultValue = "") String assignee,
            Authentication authentication) {
        WorkReport parent = assertCanEditReport(workReportId, authentication);
        WorkSubTask subTask = workReportService.addSubTask(workReportId, title, assignee);
        if (assignee != null && !assignee.isBlank()) {
            bell(List.of(assignee), actorOf(authentication),
                    "📌 Bạn được giao việc con: " + title,
                    parent != null ? "Thuộc công việc: " + parent.getTaskTitle() : "", workReportId);
            workMailService.checklistAssigned(parent, title, assignee, actorOf(authentication));
        }
        return subTask;
    }

    @PostMapping("/subtasks/toggle")
    @ResponseBody
    public WorkSubTask toggleSubTask(
            @RequestParam("subTaskId") Long subTaskId,
            @RequestParam("completed") Boolean completed,
            Authentication authentication) {
        assertCanAccessSubTask(subTaskId, authentication);
        return workReportService.toggleSubTask(subTaskId, completed);
    }

    @PostMapping("/subtasks/delete")
    @ResponseBody
    public String deleteSubTask(@RequestParam("subTaskId") Long subTaskId,
                                Authentication authentication) {
        assertCanAccessSubTask(subTaskId, authentication);
        try {
            workReportService.deleteSubTask(subTaskId);
            return "success";
        } catch (Exception e) {
            return "error";
        }
    }

    @GetMapping("/comments")
    @ResponseBody
    public List<WorkComment> getComments(@RequestParam("workReportId") Long workReportId,
                                         Authentication authentication) {
        assertCanAccessReport(workReportId, authentication);
        return workReportService.getComments(workReportId);
    }

    @PostMapping("/comments/add")
    @ResponseBody
    public WorkComment addComment(
            @RequestParam("workReportId") Long workReportId,
            @RequestParam("author") String author,
            @RequestParam("content") String content,
            Authentication auth) {
        assertCanAccessReport(workReportId, auth);
        String commenter = (auth != null && auth.getName() != null) ? auth.getName() : author;
        if (commenter == null || commenter.trim().isEmpty()) commenter = "Anonymous";
        WorkComment comment = workReportService.addComment(workReportId, commenter, content);

        // Chuông cho những người liên quan (người làm, người tạo, watchers) — trừ người bình luận
        WorkReport report = workReportService.getReportById(workReportId);
        if (report != null && content != null) {
            String preview = content.length() > 80 ? content.substring(0, 80) + "..." : content;
            bell(relatedOf(report), commenter.split("@")[0].trim().toLowerCase(),
                    "💬 Bình luận mới ở: " + report.getTaskTitle(),
                    nameOf(commenter) + ": " + preview, workReportId);
        }
        return comment;
    }


    @GetMapping("/detail/{id}")
    @ResponseBody
    public Map<String, Object> getDetail(@PathVariable("id") Long id, Authentication authentication) {
        Map<String, Object> res = new HashMap<>();
        WorkReport r = workReportService.getReportById(id);
        // Chặn đọc lén qua API: chỉ trả chi tiết nếu báo cáo nằm trong phạm vi
        // user được thấy (cùng luật với danh sách — mình tạo / được giao / được tag).
        if (r != null && !visibleOnly(List.of(r), authentication).isEmpty()) {
            res.put("report", r);
            res.put("dueLocked", r.deadlineLockedFor(currentHandle(authentication), isSystemAdmin(authentication)));
            res.put("reviewLabel", WorkBoardColumnService.reviewLabelOf(r, boardColumnService.reviewLabels()));
            boolean canEdit = editableIds(authentication).contains(id); // false = việc cha chỉ xem + bình luận
            res.put("canEdit", canEdit);
            res.put("sprint", sprintPage.choiceOf(r, currentHandle(authentication), canEdit)); // null = không hiện ô chọn sprint
            List<WorkSubTask> subtasks = workReportService.getSubTasks(id);
            res.put("subtasks", subtasks);
            List<WorkReport> children = visibleOnly(workReportService.getChildReports(id), authentication);
            res.put("childReports", children);
            List<WorkComment> comments = workReportService.getComments(id);
            res.put("comments", comments);
            // Họ tên hiển thị thay cho tài khoản (dev02 → Nguyễn Văn A), chỉ của người có trong việc này
            List<String> people = new ArrayList<>(Arrays.asList(r.getCreatedBy(), r.getAssignee(), r.getWatchers(), r.getAssignedBy()));
            children.forEach(c -> people.add(c.getAssignee()));
            subtasks.forEach(s -> people.add(s.getAssignee()));
            comments.forEach(c -> people.add(c.getAuthor()));
            res.put("names", WorkReportPeopleNames.build(people, appUserRepository.findAll()));
            res.put("reactions", reactionService.summarize(
                    comments.stream().map(WorkComment::getId).collect(Collectors.toList()), currentHandle(authentication)));
        }
        return res;
    }

    /** Thả / gỡ cảm xúc (LIKE hoặc HEART) trên một bình luận — người xem được công việc mới thả được. */
    @PostMapping("/comments/react")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> reactToComment(@RequestParam("commentId") Long commentId,
                                                              @RequestParam("type") String type,
                                                              Authentication authentication) {
        Long reportId = reactionService.reportIdOf(commentId);
        if (reportId == null) return ResponseEntity.notFound().build();
        assertCanAccessReport(reportId, authentication);
        try {
            return ResponseEntity.ok(reactionService.toggle(commentId, currentHandle(authentication), type));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * Kéo thẻ trên Bảng: lưu thẻ nằm cột nào + thứ tự các thẻ trong cột. Đổi trạng thái (và mọi luật
     * nghiệp vụ đi kèm) vẫn qua /update-inline — client gọi trước, nên ở đây chỉ nhận khi trạng thái
     * của việc đã khớp cột. Chỉ sắp các thẻ người dùng có quyền xem.
     */
    @PostMapping("/board/move")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> moveOnBoard(
            @RequestParam("id") Long id,
            @RequestParam("columnId") Long columnId,
            @RequestParam(value = "order", required = false) String order,
            Authentication authentication) {
        WorkReport card = assertCanEditReport(id, authentication);
        WorkBoardColumn column = boardColumnService.find(columnId);
        if (!column.getStatus().equals(WorkReportBoardAndCalendarViewBuilder.normalizedStatus(card))) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("status", "error",
                    "message", column.isReview() ? "Chỉ việc đã hoàn thành mới đưa vào ô đánh giá được."
                            : "Trạng thái công việc chưa khớp với cột, vui lòng tải lại trang."));
        }
        // Ô đánh giá: đưa vào / đổi ô / rút ra đều là đổi đánh giá → chỉ người tạo việc hoặc Admin (giống khoá hạn chót)
        Map<Long, String> reviewLabels = boardColumnService.reviewLabels();
        boolean reviewed = "COMPLETED".equals(column.getStatus()) && reviewLabels.containsKey(card.getBoardColumnId());
        boolean changesReview = !columnId.equals(card.getBoardColumnId()) && (column.isReview() || reviewed);
        String me = currentHandle(authentication);
        if (changesReview && !isSystemAdmin(authentication)
                && (card.getCreatedBy() == null || !card.getCreatedBy().trim().equalsIgnoreCase(me))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("status", "error",
                    "message", "Chỉ người tạo việc hoặc Admin mới được đánh giá / đổi đánh giá công việc này."));
        }
        if (column.isReview()) {
            // Không nhận thứ tự từ client: chỉ đặt đúng thẻ vừa kéo (ô đánh giá xếp theo ngày hoàn thành),
            // nếu không ai cũng "đánh giá" được việc khác bằng cách gửi kèm id trong order.
            boardColumnService.placeCards(columnId, List.of(id));
            if (changesReview) {
                bell(relatedOf(card), me, "⭐ Đánh giá: " + column.getName(),
                        nameOf(me) + " đã đánh giá việc \"" + card.getTaskTitle() + "\": " + column.getName(), id);
            }
            return ResponseEntity.ok(Map.of("status", "success"));
        }
        List<Long> ids = WorkBoardColumnController.parseIds(order);
        if (ids.size() > MAX_BOARD_ORDER_IDS) { // mỗi id = vài truy vấn: chặn danh sách gửi lên bất thường
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", "Cột có quá nhiều thẻ để sắp xếp."));
        }
        if (!ids.contains(id)) ids.add(id);
        List<WorkReport> candidates = ids.stream().distinct().map(workReportService::getReportById)
                .filter(Objects::nonNull)
                .filter(r -> column.getStatus().equals(WorkReportBoardAndCalendarViewBuilder.normalizedStatus(r)))
                // việc đang nằm trong ô đánh giá không bị kéo ra chỉ vì id của nó có trong danh sách thứ tự
                .filter(r -> r.getId().equals(id) || !"COMPLETED".equals(column.getStatus()) || !reviewLabels.containsKey(r.getBoardColumnId()))
                .collect(Collectors.toList());
        Set<Long> editable = editableIds(authentication); // thẻ việc cha chỉ-xem không bị xếp lại
        Set<Long> allowed = candidates.stream().map(WorkReport::getId).filter(editable::contains).collect(Collectors.toSet());
        boardColumnService.placeCards(columnId, ids.stream().distinct().filter(allowed::contains).collect(Collectors.toList()));
        return ResponseEntity.ok(Map.of("status", "success"));
    }

    @PostMapping("/api/quick-create")
    @ResponseBody
    public Map<String, Object> quickCreateReport(
            @RequestParam("taskTitle") String taskTitle,
            @RequestParam(value = "status", required = false, defaultValue = "PLANNING") String status,
            @RequestParam(value = "projectName", required = false, defaultValue = "Dự án chung") String projectName,
            @RequestParam(value = "assignee", required = false) String assignee,
            @RequestParam(value = "parentId", required = false) String parentIdStr,
            @RequestParam(value = "boardColumnId", required = false) Long boardColumnId,
            @RequestParam(value = "sprintId", required = false) Long sprintId,
            Authentication authentication) {
        Map<String, Object> res = new HashMap<>();
        try {
            if (assignee == null || assignee.trim().isEmpty()) {
                assignee = currentHandle(authentication);
            }
            Long parentId = null;
            if (parentIdStr != null && !parentIdStr.trim().isEmpty() && !parentIdStr.trim().equalsIgnoreCase("null")) {
                try {
                    parentId = Long.parseLong(parentIdStr.trim());
                } catch (Exception e) {}
            }
            if (parentId != null && parentId > 0) assertCanEditReport(parentId, authentication);
            WorkReport report = new WorkReport();
            if (parentId != null && parentId > 0) {
                report.setParentId(parentId);
            } else {
                report.setParentId(null);
            }
            report.setProjectName(projectName != null ? projectName.trim() : "Dự án chung");
            report.setTaskTitle(taskTitle != null ? taskTitle.trim() : "Nhiệm vụ mới");
            report.setAssignee(assignee.trim().toLowerCase());
            report.setCreatedBy(currentHandle(authentication));
            report.assignedBy(currentHandle(authentication));
            if (status == null || status.trim().isEmpty() || "null".equalsIgnoreCase(status.trim())) {
                status = "PLANNING";
            }
            report.setStatus(status.trim().toUpperCase());
            report.setProgressPercentage(0);
            report.setStartDate(LocalDateTime.now());
            // Thêm thẻ ngay trong 1 cột tự đặt của Bảng: thẻ nằm luôn ở cột đó (xếp sau các thẻ đã sắp tay)
            // Không nhận id ô đánh giá: việc chỉ vào ô đánh giá qua /board/move (có kiểm quyền + phải đã hoàn thành)
            if (boardColumnId != null && report.getParentId() == null
                    && !boardColumnService.reviewLabels().containsKey(boardColumnId)) report.setBoardColumnId(boardColumnId);
            // createdBy đã đặt ở trên bằng currentHandle(): KHÔNG ghi đè bằng getName() — với Microsoft OAuth
            // getName() là tên hiển thị, lệch handle → người tạo bị khoá kéo thẻ / không xoá được việc của mình.
            WorkReport saved = sprintId == null ? workReportService.saveReport(report)
                    : sprintService.saveInSprint(report, sprintId, currentHandle(authentication));
            System.out.println(">>> [QUICK CREATE DB SUCCESS] Đã lưu nhanh công việc vào Database: ID=" + saved.getId() + ", ParentId=" + parentId + ", Title=" + saved.getTaskTitle() + ", Status=" + saved.getStatus());
            bell(List.of(saved.getAssignee()), actorOf(authentication), "📋 Bạn được giao việc mới: " + saved.getTaskTitle(),
                    "Dự án " + saved.getProjectName() + " — giao bởi " + nameOf(saved.getCreatedBy()), saved.getId());
            workMailService.taskAssigned(saved, actorOf(authentication));
            res.put("status", "success");
            res.put("id", saved.getId());
        } catch (ResponseStatusException e) {
            throw e; // 403/404 về đúng mã lỗi, không nuốt thành "error"
        } catch (Exception e) {
            System.err.println(">>> [QUICK CREATE ERROR] Lỗi lưu database: " + e.getMessage());
            e.printStackTrace();
            res.put("status", "error");
            res.put("message", e.getMessage());
        }
        return res;
    }

    /** Người tạo báo cáo chốt hoàn thành việc cha đang dừng ở 90% chờ xác nhận. */
    @PostMapping("/api/{id}/confirm-complete")
    @ResponseBody
    public Map<String, Object> confirmComplete(@PathVariable("id") Long id, Authentication authentication) {
        Map<String, Object> res = new HashMap<>();
        try {
            WorkReport saved = workReportService.confirmCompletion(id, currentHandle(authentication));
            res.put("status", "success");
            res.put("progressPercentage", saved.getProgressPercentage());
            res.put("reportStatus", saved.getStatus());
        } catch (Exception e) {
            res.put("status", "error");
            res.put("message", e.getMessage());
        }
        return res;
    }

    @PostMapping("/api/create-subtask")
    @ResponseBody
    public Map<String, Object> createSubtaskApi(
            @RequestParam("parentId") Long parentId,
            @RequestParam("taskTitle") String taskTitle,
            @RequestParam(value = "assignee", required = false) String assignee,
            @RequestParam(value = "watchers", required = false) String watchers,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "dueDate", required = false) String dueDateStr,
            @RequestParam(value = "progress", required = false) Integer progress,
            Authentication authentication) {
        assertCanEditReport(parentId, authentication);
        Map<String, Object> res = new HashMap<>();
        try {
            WorkReport child = workReportService.createSubReport(parentId, taskTitle, assignee, watchers, status, dueDateStr, progress);
            child.setCreatedBy(currentHandle(authentication));
            child.assignedBy(currentHandle(authentication));
            workReportService.saveReport(child);
            WorkReport parent = workReportService.getReportById(parentId);
            bell(List.of(child.getAssignee()), actorOf(authentication), "📋 Bạn được giao việc mới: " + child.getTaskTitle(),
                    "Việc con của: " + parent.getTaskTitle() + " — giao bởi " + nameOf(child.getCreatedBy()), child.getId());
            workMailService.taskAssigned(child, actorOf(authentication));
            if (child.getWatchers() != null) {
                bell(List.of(child.getWatchers().split(",")), actorOf(authentication), "👀 Bạn được gắn theo dõi: " + child.getTaskTitle(),
                        "Việc con của: " + parent.getTaskTitle(), child.getId());
            }
            res.put("status", "success");
            res.put("id", child.getId());
            res.put("report", child);
        } catch (Exception e) {
            res.put("status", "error");
            res.put("message", e.getMessage());
        }
        return res;
    }
}

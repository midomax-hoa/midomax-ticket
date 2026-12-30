package vn.midomax.helpdesk;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Sprint qua trang thật: tab Sprint theo vai trò, bộ lọc ?sprint= ở mọi chế độ xem, link giữ sprint, người ngoài. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkSprintPagesTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkProjectService projects;
    @Autowired private WorkSprintService sprints;
    @Autowired private WorkReportRepository reports;
    @Autowired private AppUserRepository users;
    @MockitoBean private GraphEmailService graphEmailService; // không bao giờ gọi Microsoft

    private Long id, sprint, inTask, childTask, outTask, laterTask;

    @BeforeEach
    void setUp() {
        String[][] people = {{"yspo", "Lê Văn Chủ"}, {"ysmem", "Phạm Văn Làm"}, {"ysout", "Vũ Văn Ngoài"}, {"ysadmin", "Hồ Thị Quản"}};
        for (String[] p : people) users.save(new AppUser(p[0] + "@midomax.vn", p[1], "ROLE_USER"));
        id = projects.create("Ys Dự án", WorkProjectService.Charter.EMPTY, "yspo", false).getId();
        projects.addMember(id, "ysmem", WorkProjectRole.MEMBER, "yspo", false);
        sprint = sprints.create(id, new WorkSprintService.Form("Ys Chặng 1", "Mục tiêu <b>x</b>", LocalDate.now().minusDays(2),
                LocalDate.now().plusDays(3)), "yspo").getId();
        inTask = task("YsTrong", "Ys Dự án", "yspo", "PROGRESS", null);
        childTask = task("YsCon", "Tên lệch", "yspo", "PROGRESS", inTask); // việc con ghi tên dự án lệch vẫn theo việc cha
        outTask = task("YsNgoaiSprint", "Ys Dự án", "ysmem", "PROGRESS", null);
        laterTask = task("YsDeSau", "Ys Dự án", "ysmem", "BACKLOG", null);
        task("YsDuAnKhac", "Ys Khác", "yspo", "PROGRESS", null);
        sprints.addTasks(sprint, List.of(inTask), "yspo");
        sprints.start(id, sprint, "yspo");
    }

    private Long task(String title, String project, String owner, String status, Long parentId) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName(project);
        r.setAssignee(owner);
        r.setCreatedBy(owner);
        r.setStatus(status);
        r.setParentId(parentId);
        return reports.saveAndFlush(r).getId();
    }

    private ResultActions as(String handle, String role, MockHttpServletRequestBuilder req) throws Exception {
        String email = handle + "@midomax.vn";
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "email", email, "preferred_username", email));
        return mockMvc.perform(req.with(oidcLogin().oidcUser(new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority(role)), token, "preferred_username"))));
    }

    private ResultActions as(String handle, MockHttpServletRequestBuilder req) throws Exception {
        return as(handle, "ROLE_IT", req);
    }

    private String html(String handle, MockHttpServletRequestBuilder req) throws Exception {
        return as(handle, req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private Map<String, Object> model(String handle, String view, String... params) throws Exception {
        MockHttpServletRequestBuilder req = get("/work-reports").param("view", view);
        for (int i = 0; i < params.length; i += 2) req.param(params[i], params[i + 1]);
        return as(handle, req).andExpect(status().isOk()).andReturn().getModelAndView().getModel();
    }

    /** Phần của dự án, bỏ đầu khung chung (avatar mọi người, việc của chính người xem) giống trang Bảng. */
    private static String content(String page) {
        return page.substring(page.indexOf("class=\"wp-section\""));
    }

    private MockHttpServletRequestBuilder tab() {
        return get("/work-reports/projects/" + id).param("tab", "sprint");
    }

    // ===== Bộ lọc =====

    @Test
    void sprintFilterAppliesToEveryView() throws Exception {
        String s = sprint.toString();
        String board = html("ysmem", get("/work-reports").param("view", "board").param("sprint", s));
        String cards = board.substring(board.indexOf("id=\"wrBoard\""), board.indexOf("id=\"taskDetailModal\""));
        assertThat(cards).contains("YsTrong").doesNotContain("YsNgoaiSprint", "YsDuAnKhac");
        assertThat(board).contains("id=\"wrSprintBar\"", "Xong 0/1 việc", "còn 3 ngày", "?tab=sprint",
                "data-quick-sprint value=\"" + s + "\"", "data-quick-project value=\"Ys Dự án\"");

        assertThat(((Map<?, ?>) model("ysmem", "list", "sprint", s).get("reportsByProjectMap")).values().toString()).isNotEmpty();
        assertThat((List<?>) model("ysmem", "list", "sprint", s).get("reports")).extracting("taskTitle").containsExactly("YsTrong");
        assertThat((List<?>) model("ysmem", "calendar", "sprint", s).get("calendarEvents")).hasSizeLessThanOrEqualTo(2);
        WorkReportTimelineAndDashboardViewBuilder.Timeline timeline =
                (WorkReportTimelineAndDashboardViewBuilder.Timeline) model("ysmem", "timeline", "sprint", s).get("timeline");
        assertThat(timeline.groups()).flatExtracting(WorkReportTimelineAndDashboardViewBuilder.TimelineGroup::rows)
                .extracting(WorkReportTimelineAndDashboardViewBuilder.TimelineRow::title).containsExactly("YsTrong", "YsCon");
        assertThat(model("ysmem", "dashboard", "sprint", s).get("dashTotals")).extracting("total").isEqualTo(2L);
        // Backlog không thuộc sprint nào: vẫn hiện việc để sau của dự án
        assertThat((List<?>) model("ysmem", "backlog", "sprint", s).get("backlogItems")).extracting("taskTitle").containsExactly("YsDeSau");
    }

    @Test
    void exportFollowsSprint() throws Exception {
        assertThat(exported("ysmem", sprint.toString())).containsExactlyInAnyOrder("YsTrong", "YsCon");
        assertThat(exported("ysmem", "abc")).contains("YsTrong", "YsNgoaiSprint");
    }

    private List<String> exported(String who, String s) throws Exception {
        byte[] file = as(who, get("/work-reports/export").param("sprint", s)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        List<String> titles = new ArrayList<>();
        try (var wb = WorkbookFactory.create(new ByteArrayInputStream(file))) {
            for (Row row : wb.getSheetAt(0)) if (row.getRowNum() > 2) titles.add(row.getCell(3).getStringCellValue().replaceAll("^\\W+", ""));
        }
        return titles;
    }

    @Test
    void anotherProjectDropsSprintButItsOwnKeepsIt() throws Exception {
        String s = sprint.toString();
        assertThat(model("yspo", "list", "sprint", s, "project", "Ys Dự án").get("currentSprint")).isEqualTo(List.of(sprint));
        assertThat(model("yspo", "list", "sprint", s, "project", "ALL").get("pickedProjects")).isEqualTo(List.of("Ys Dự án"));
        assertThat(model("yspo", "list", "sprint", s, "project", "Ys Khác").get("currentSprint")).isEqualTo(List.of());
        // Form lọc dự án gửi đi mà không tick gì = mọi dự án
        assertThat(model("yspo", "list", "sprint", s, "project", "").get("currentSprint")).isEqualTo(List.of());
        // Ô lọc sprint theo dự án đang chọn
        assertThat((List<?>) model("yspo", "list", "project", "Ys Khác").get("sprintOptions")).isEmpty();
        assertThat((List<?>) model("yspo", "list").get("sprintOptions")).hasSize(1);
    }

    @Test
    void everyLinkAndFormKeepsSprint() throws Exception {
        for (int i = 0; i < 51; i++) { // đủ hai trang ở Danh sách
            sprints.addTasks(sprint, List.of(task("YsThem" + i, "Ys Dự án", "yspo", "PROGRESS", null)), "yspo");
        }
        String s = sprint.toString();
        for (String view : new String[]{"board", "backlog", "list", "calendar", "timeline", "dashboard"}) {
            String page = html("yspo", get("/work-reports").param("view", view).param("sprint", s).param("assignee", "yspo"));
            Matcher links = Pattern.compile("<a\\b[^>]*href=\"(/work-reports(?:/export)?\\?[^\"]*)\"[^>]*>").matcher(page);
            int kept = 0;
            while (links.find()) {
                // Ba lối bỏ sprint có chủ ý: Bỏ lọc, Mọi dự án, Mọi sprint
                boolean drops = links.group().contains("wr-clear") || links.group().contains("data-sprint-off") || links.group(1).contains("project=ALL");
                assertThat(links.group(1).contains("sprint=" + s)).as(view + " " + links.group()).isEqualTo(!drops);
                if (!drops) kept++;
            }
            assertThat(kept).as(view).isGreaterThan(8);
            Matcher forms = Pattern.compile("(?s)<form method=\"get\" action=\"/work-reports\".*?</form>").matcher(page);
            while (forms.find()) assertThat(forms.group()).as(view).contains("name=\"sprint\" value=\"" + s + "\"");
            if (view.equals("list")) assertThat(page).containsPattern("page=2&amp;sprint=" + s);
        }
        assertThat(html("yspo", get("/work-reports").param("view", "board"))).doesNotContain("sprint=&amp;", "id=\"wrSprintBar\"");
    }

    @Test
    void outsiderSprintParamIsIgnoredAndLeaksNothing() throws Exception {
        Long own = task("YsRieng", "Ys Dự án", "ysout", "PROGRESS", null); // có việc mang tên dự án nhưng không ở trong dự án
        sprints.addTasks(sprint, List.of(own), "yspo");
        for (String[] who : new String[][]{{"ysout", "ROLE_IT"}, {"ysadmin", "ROLE_ADMIN"}}) {
            for (String view : new String[]{"board", "list", "dashboard"}) {
                String with = as(who[0], who[1], get("/work-reports").param("view", view).param("sprint", sprint.toString()))
                        .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.model().attribute("currentSprint", List.of()))
                        .andReturn().getResponse().getContentAsString();
                assertThat(with).doesNotContain("Ys Chặng 1", "YsTrong", "wrSprintBtn", "wrSprintBar");
            }
        }
        assertThat((List<?>) model("ysout", "list", "sprint", sprint.toString()).get("reports")).extracting("taskTitle").containsExactly("YsRieng");
        assertThat(exported("ysout", sprint.toString())).containsExactly("YsRieng");
        as("ysout", get("/work-reports/detail/" + own)).andExpect(jsonPath("$.report.id").value(own)).andExpect(jsonPath("$.sprint").isEmpty());
        as("ysout", post("/work-reports/task-sprint").param("id", own.toString()).param("sprintId", sprint.toString())).andExpect(status().isNotFound());
        as("ysout", post("/work-reports/api/quick-create").param("taskTitle", "YsChui").param("projectName", "Ys Dự án")
                .param("sprintId", sprint.toString())).andExpect(status().isNotFound());
        assertThat(reports.findAll()).extracting(WorkReport::getTaskTitle).doesNotContain("YsChui");
    }

    // ===== Popup, thêm nhanh, Backlog =====

    @Test
    void detailPopupChangesSprint() throws Exception {
        as("ysmem", get("/work-reports/detail/" + outTask)).andExpect(jsonPath("$.sprint.canEdit").value(true))
                .andExpect(jsonPath("$.sprint.current").isEmpty()).andExpect(jsonPath("$.sprint.options[0].name").value("Ys Chặng 1"));
        as("ysmem", get("/work-reports/detail/" + inTask)).andExpect(jsonPath("$.sprint.canEdit").value(false))
                .andExpect(jsonPath("$.sprint.current").value(sprint));
        as("yspo", get("/work-reports/detail/" + childTask)).andExpect(jsonPath("$.sprint").isEmpty());

        as("ysmem", post("/work-reports/task-sprint").param("id", outTask.toString()).param("sprintId", sprint.toString())).andExpect(status().isOk());
        assertThat(reports.findById(outTask).orElseThrow().getSprintId()).isEqualTo(sprint);
        as("ysmem", post("/work-reports/task-sprint").param("id", outTask.toString()).param("sprintId", "")).andExpect(status().isOk());
        assertThat(reports.findById(outTask).orElseThrow().getSprintId()).isNull();
        as("ysmem", post("/work-reports/task-sprint").param("id", inTask.toString()).param("sprintId", "")).andExpect(status().isForbidden());
        as("yspo", post("/work-reports/task-sprint").param("id", childTask.toString()).param("sprintId", sprint.toString()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("việc cha")));
    }

    @Test
    void quickCreateEntersSprintOrCreatesNothing() throws Exception {
        MockHttpServletRequestBuilder ok = post("/work-reports/api/quick-create").param("taskTitle", "YsNhanh")
                .param("projectName", "Ys Dự án").param("sprintId", sprint.toString());
        as("ysmem", ok).andExpect(jsonPath("$.status").value("success"));
        assertThat(reports.findAll()).filteredOn(r -> "YsNhanh".equals(r.getTaskTitle())).extracting(WorkReport::getSprintId).containsExactly(sprint);
        as("ysmem", post("/work-reports/api/quick-create").param("taskTitle", "YsSaiDuAn").param("projectName", "Ys Khác")
                .param("sprintId", sprint.toString())).andExpect(jsonPath("$.status").value("error"));
        assertThat(reports.findAll()).extracting(WorkReport::getTaskTitle).doesNotContain("YsSaiDuAn");
    }

    @Test
    void backlogOffersOpenSprintsForOwnTasksAndTagsShowOnBoardAndList() throws Exception {
        assertThat(html("ysmem", get("/work-reports").param("view", "backlog"))).contains("data-bl-sprint=\"" + sprint + "\"", "Ys Chặng 1 (đang chạy)");
        reports.findById(laterTask).ifPresent(t -> { t.setCreatedBy("yspo"); t.setAssignee("yspo"); reports.saveAndFlush(t); });
        assertThat(html("ysmem", get("/work-reports").param("view", "backlog"))).contains("YsDeSau").doesNotContain("data-bl-sprint=");
        for (String view : new String[]{"board", "list"}) {
            assertThat(html("ysmem", get("/work-reports").param("view", view))).contains("title=\"Sprint: Ys Chặng 1\"");
        }
    }

    // ===== Tab Sprint =====

    /** Sprint chưa có việc: nói vì sao chưa có biểu đồ, và thêm được việc mới ngay tại đó. */
    @Test
    void emptySprintExplainsMissingChartAndTakesNewTasks() throws Exception {
        Long empty = projects.create("Ys Trống", WorkProjectService.Charter.EMPTY, "yspo", false).getId();
        projects.addMember(empty, "ysmem", WorkProjectRole.MEMBER, "yspo", false);
        Long chang = sprints.create(empty, new WorkSprintService.Form("Ys Chặng trống", null, LocalDate.now(), LocalDate.now().plusDays(5)), "yspo").getId();
        MockHttpServletRequestBuilder page = get("/work-reports/projects/" + empty).param("tab", "sprint");
        assertThat(html("ysmem", page)).contains("sẽ hiện khi sprint đã bắt đầu", "data-wp-quick-task", "Dự án chưa có việc nào");
        sprints.start(empty, chang, "yspo");
        assertThat(html("ysmem", page)).contains("Chưa có biểu đồ vì sprint chưa có việc nào", "value=\"yspo\">Lê Văn Chủ</option>")
                .doesNotContain("class=\"wp-bd\"", "Mọi việc chưa xong của dự án");

        // Đúng những ô mà form trong thẻ sprint gửi
        as("ysmem", post("/work-reports/api/quick-create").param("taskTitle", "YsViecDau").param("projectName", "Ys Trống")
                .param("sprintId", chang.toString()).param("assignee", "yspo")).andExpect(jsonPath("$.status").value("success"));
        assertThat(html("ysmem", page)).contains("class=\"wp-bd\"", "Còn 1 việc, đang đúng kế hoạch.", "YsViecDau")
                .doesNotContain("Chưa có biểu đồ");

        projects.setClosed(empty, true, "yspo", false);
        assertThat(html("ysmem", page)).doesNotContain("data-wp-quick-task");
    }

    @Test
    void sprintTabForEachRole() throws Exception {
        String po = html("yspo", tab());
        assertThat(po).contains("Ys Chặng 1", "Sprint đang chạy", "còn 3 ngày", "Lập sprint", "wpSprintClose" + sprint, "wpSprintEdit" + sprint,
                "<polyline class=\"wp-bd-actual\" points=\"30.0,", "Biểu đồ việc còn lại: đầu sprint còn 1 trên 1 việc",
                "YsTrong", "YsNgoaiSprint", "YsDeSau", "Về Backlog", "Mục tiêu &lt;b&gt;x&lt;/b&gt;", "một chặng làm việc ngắn");
        assertThat(content(po)).doesNotContain("YsDuAnKhac", "YsCon<");
        String mem = html("ysmem", tab());
        assertThat(mem).contains("Ys Chặng 1", "YsTrong", "name=\"task\" value=\"" + outTask + "\"")
                .doesNotContain("Lập sprint mới", "wpSprintClose", "wpSprintEdit", "value=\"" + inTask + "\"");
        String admin = as("ysadmin", "ROLE_ADMIN", tab()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(admin).contains("Bạn không ở trong dự án này").doesNotContain("Ys Chặng 1", "YsTrong", "Lập sprint");
        for (String page : new String[]{po, mem}) {
            String main = page.substring(page.indexOf("id=\"main-content\""));
            assertThat(main.replaceAll("value=\"[^\"]*\"", "")).doesNotContain("yspo", "ysmem");
        }

        projects.setClosed(id, true, "yspo", false);
        assertThat(html("yspo", tab())).contains("Ys Chặng 1").doesNotContain("Lập sprint mới", "wpSprintClose", "name=\"task\"");
    }

    @Test
    void sprintFormsWorkAndKeepTypedTextOnError() throws Exception {
        String base = "/work-reports/projects/" + id;
        String back = base + "?tab=sprint";
        as("yspo", post(base + "/sprints").param("name", "Ys Chặng 2").param("startDate", "").param("endDate", ""))
                .andExpect(redirectedUrl(back)).andExpect(flash().attributeExists("successMessage"));
        String page = html("yspo", tab().flashAttr("errorMessage", "Ngày sai").flashAttr("sprintForm",
                Map.of("key", sprint.toString(), "name", "Đang gõ dở")));
        assertThat(page).containsOnlyOnce("data-wp-open=\"true\"").contains("value=\"Đang gõ dở\"", "Chuyển sang Ys Chặng 2");
        as("yspo", post(base + "/sprints").param("name", "Ys sai").param("startDate", "31/31/2027"))
                .andExpect(redirectedUrl(back)).andExpect(flash().attributeExists("errorMessage", "sprintForm"));
        as("yspo", post(base + "/sprints/" + sprint + "/update").param("name", "Ys Chặng 1").param("startDate", "").param("endDate", ""))
                .andExpect(flash().attributeExists("errorMessage", "sprintForm"));

        as("yspo", post(base + "/sprint-tasks").param("sprintId", sprint.toString())).andExpect(flash().attributeExists("errorMessage"));
        as("yspo", post(base + "/sprint-tasks").param("sprintId", sprint.toString()).param("task", outTask.toString(), laterTask.toString()))
                .andExpect(redirectedUrl(back)).andExpect(flash().attribute("successMessage", "Đã đưa 2 việc vào sprint."));
        as("yspo", post(base + "/sprint-tasks/remove").param("task", laterTask.toString())).andExpect(flash().attributeExists("successMessage"));
        as("yspo", post(base + "/sprints/" + sprint + "/close").param("moveTo", "NONE"))
                .andExpect(flash().attribute("successMessage", "Đã đóng sprint. Đã chuyển 2 việc chưa xong."));
        assertThat(html("yspo", tab())).contains("Đã đóng", "Xong 0/2 việc");
        for (String path : new String[]{"/sprints", "/sprints/" + sprint + "/start", "/sprints/" + sprint + "/delete"}) {
            as("ysmem", post(base + path).param("name", "x")).andExpect(status().isForbidden());
        }
    }

    @Test
    void doneTaskInClosedSprintCannotBeTakenOut() throws Exception {
        reports.findById(inTask).ifPresent(t -> { t.setStatus("COMPLETED"); t.setProgressPercentage(100); reports.saveAndFlush(t); });
        sprints.close(id, sprint, null, "yspo");
        as("yspo", get("/work-reports/detail/" + inTask)).andExpect(jsonPath("$.sprint.canEdit").value(false))
                .andExpect(jsonPath("$.sprint.current").value(sprint));
        as("yspo", post("/work-reports/task-sprint").param("id", inTask.toString()).param("sprintId", ""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("đã đóng")));
        assertThat(reports.findById(inTask).orElseThrow().getSprintId()).isEqualTo(sprint);
    }
}

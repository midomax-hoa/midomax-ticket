package vn.midomax.helpdesk;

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

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Quyền theo vai trò dự án qua API thật: PO, Scrum Master, thành viên, người ngoài, Admin ngoài dự án. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkProjectReportAccessTest {

    private static final String NO_GRANT_DEPT = "ZQXNOGRANT"; // phòng ban không có trong ma trận phân hệ

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkProjectService projects;
    @Autowired private WorkReportRepository reports;
    @Autowired private AppUserRepository users;
    @MockitoBean private GraphEmailService graphEmailService; // không bao giờ gọi Microsoft

    private WorkReport root;
    private WorkReport child;

    @BeforeEach
    void setUp() {
        for (String h : new String[]{"zqppo", "zqpsm", "zqpmem", "zqpnew", "zqpout", "zqpdev"}) {
            AppUser u = new AppUser(h + "@midomax.vn", "Zqp " + h, "ROLE_USER");
            u.setDepartment(NO_GRANT_DEPT);
            users.save(u);
        }
        WorkProject p = projects.create("Zqp Dự án", WorkProjectService.Charter.EMPTY, "zqppo", false);
        projects.addMember(p.getId(), "zqpsm", WorkProjectRole.SCRUM_MASTER, "zqppo", false);
        projects.addMember(p.getId(), "zqpmem", WorkProjectRole.MEMBER, "zqppo", false);
        root = task("ZqpGoc", " zqp DỰ ÁN", null);
        child = task("ZqpCon", "Dự án chung", root.getId()); // tên dự án của việc con lệch với việc cha
    }

    private WorkReport task(String title, String project, Long parentId) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName(project);
        r.setAssignee("zqpdev");
        r.setCreatedBy("zqpdev");
        r.setParentId(parentId);
        return reports.saveAndFlush(r);
    }

    private ResultActions as(String handle, String role, MockHttpServletRequestBuilder req) throws Exception {
        String email = handle + "@midomax.vn";
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "email", email, "preferred_username", email));
        return mockMvc.perform(req.with(oidcLogin().oidcUser(new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority(role)), token, "preferred_username"))));
    }

    private ResultActions as(String handle, MockHttpServletRequestBuilder req) throws Exception {
        return as(handle, "ROLE_USER", req);
    }

    private MockHttpServletRequestBuilder detail(WorkReport r) {
        return get("/work-reports/detail/" + r.getId());
    }

    private MockHttpServletRequestBuilder inline(WorkReport r, String field, String value) {
        return post("/work-reports/update-inline").param("id", r.getId().toString()).param(field, value);
    }

    private WorkReport reload(WorkReport r) {
        return reports.findById(r.getId()).orElseThrow();
    }

    @Test
    void poAndScrumMasterSeeEditAndReassignWholeTree() throws Exception {
        for (String who : new String[]{"zqppo", "zqpsm"}) {
            as(who, detail(root)).andExpect(status().isOk()).andExpect(jsonPath("$.canEdit").value(true))
                    .andExpect(jsonPath("$.childReports.length()").value(1));
            as(who, detail(child)).andExpect(jsonPath("$.canEdit").value(true));
            as(who, get("/work-reports/comments").param("workReportId", child.getId().toString())).andExpect(status().isOk());
            as(who, inline(root, "assignee", who)).andExpect(content().string("success"));
            assertThat(reload(root).getAssignee()).isEqualTo(who);
        }
        // Form đầy đủ cũng giao lại được việc cha
        as("zqppo", post("/work-reports/update").param("id", root.getId().toString()).param("assignee", "zqpmem"))
                .andExpect(redirectedUrl("/work-reports"));
        assertThat(reload(root).getAssignee()).isEqualTo("zqpmem");
        // Xoá vẫn chỉ người tạo
        as("zqppo", post("/work-reports/delete/" + root.getId()));
        assertThat(reports.findById(root.getId())).isPresent();
    }

    @Test
    void memberSeesAndCommentsButEditsOnlyOwnTasks() throws Exception {
        as("zqpmem", detail(root)).andExpect(jsonPath("$.report.id").value(root.getId())).andExpect(jsonPath("$.canEdit").value(false));
        as("zqpmem", detail(child)).andExpect(jsonPath("$.report.id").value(child.getId()));
        as("zqpmem", get("/work-reports/comments").param("workReportId", root.getId().toString())).andExpect(status().isOk());
        as("zqpmem", inline(root, "priority", "HIGH")).andExpect(status().isForbidden());
        as("zqpmem", inline(child, "watchers", "zqpmem")).andExpect(status().isForbidden());

        // Được giao việc cha: sửa được, nhưng không tự giao lại cho người khác
        root.setAssignee("zqpmem");
        reports.saveAndFlush(root);
        as("zqpmem", inline(root, "priority", "HIGH")).andExpect(content().string("success"));
        as("zqpmem", inline(root, "assignee", "zqpout")).andExpect(status().isOk());
        assertThat(reload(root).getAssignee()).isEqualTo("zqpmem");
    }

    @Test
    void outsidersAndSystemAdminStillSeeNothing() throws Exception {
        for (String[] who : new String[][]{{"zqpout2", "ROLE_IT"}, {"zqpadmin", "ROLE_ADMIN"}}) {
            as(who[0], who[1], detail(root)).andExpect(status().isOk()).andExpect(jsonPath("$.report").doesNotExist());
            as(who[0], who[1], get("/work-reports/comments").param("workReportId", root.getId().toString())).andExpect(status().isForbidden());
            as(who[0], who[1], inline(root, "priority", "HIGH")).andExpect(status().isForbidden());
        }
    }

    /** Tên chưa lập dự án vẫn chỉ là nhãn: ở dự án khác không thấy thêm gì. */
    @Test
    void namesThatAreNotProjectsKeepOldRules() throws Exception {
        WorkReport label = task("ZqpNhan", "Zqp Chỉ là nhãn", null);
        WorkReport common = task("ZqpChung", "Dự án chung", null);
        for (WorkReport r : List.of(label, common)) {
            as("zqppo", detail(r)).andExpect(jsonPath("$.report").doesNotExist());
            as("zqppo", inline(r, "priority", "HIGH")).andExpect(status().isForbidden());
        }
    }

    /** Thành viên vào được phân hệ dù chưa có việc nào, và ô tìm kiếm ra việc của dự án; gỡ ra là hết. */
    @Test
    void membershipOpensModuleUntilRemoved() throws Exception {
        Long id = projects.findByName("Zqp Dự án").getId();
        as("zqpnew", get("/work-reports")).andExpect(redirectedUrl("/"));
        projects.addMember(id, "zqpnew", WorkProjectRole.MEMBER, "zqppo", false);
        as("zqpnew", get("/work-reports/api/suggest").param("q", "ZqpGoc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1));
        projects.removeMember(id, "zqpnew", "zqppo", false);
        as("zqpnew", get("/work-reports")).andExpect(redirectedUrl("/"));
    }

    /** Khối công việc ở trang Dashboard tính cả việc của dự án mình tham gia. */
    @Test
    void dashboardCountsProjectTasks() throws Exception {
        @SuppressWarnings("unchecked")
        Map<String, Long> totals = (Map<String, Long>) as("zqpmem", get("/dashboard")).andExpect(status().isOk())
                .andReturn().getModelAndView().getModel().get("dashTotals");
        assertThat(totals).containsEntry("total", 2L);
    }

    // ===== Chuyển việc giữa các dự án =====

    private String update(String who, WorkReport r, String project) throws Exception {
        return (String) as(who, post("/work-reports/update").param("id", r.getId().toString()).param("projectName", project).param("dailyReport", "ghi " + project))
                .andExpect(redirectedUrl("/work-reports")).andReturn().getFlashMap().get("successMessage");
    }

    private String projectOf(WorkReport r) {
        return reload(r).getProjectName();
    }

    @Test
    void assigneeAndWatcherCannotMoveTaskIntoOrOutOfProject() throws Exception {
        projects.create("Zqp Của kẻ kéo", WorkProjectService.Charter.EMPTY, "zqpout", false);
        WorkReport label = task("ZqpNhan", "Zqp Nhãn", null);
        for (WorkReport r : List.of(root, label)) {
            r.setWatchers("zqpout");
            r.setAssignee("zqpmem");
            reports.saveAndFlush(r);
        }
        String kept = "Riêng dự án giữ nguyên: chỉ người tạo việc";
        for (String who : new String[]{"zqpout", "zqpmem"}) {
            for (String to : new String[]{"Zqp Của kẻ kéo", "Zqp Chỉ là nhãn"}) {
                assertThat(update(who, root, to)).contains(kept);
                assertThat(projectOf(root)).isEqualTo(" zqp DỰ ÁN");
                assertThat(reload(root).getDailyReport()).as("các mục khác vẫn lưu").isEqualTo("ghi " + to);
            }
        }
        assertThat(update("zqpout", label, "Zqp Của kẻ kéo")).contains(kept);
        // Giữa hai tên chỉ là nhãn, hoặc chỉ khác hoa thường: như trước đây
        assertThat(update("zqpout", label, "Zqp Nhãn hai")).isEqualTo("Đã cập nhật công việc thành công!");
        assertThat(projectOf(label)).isEqualTo("Zqp Nhãn hai");
        assertThat(update("zqpmem", root, "ZQP dự án")).isEqualTo("Đã cập nhật công việc thành công!");
    }

    @Test
    void creatorAndManagersMoveTaskAndOutsiderIsToldWhoWillSeeIt() throws Exception {
        assertThat(update("zqpsm", root, "Zqp Nhãn")).isEqualTo("Đã cập nhật công việc thành công!");
        assertThat(projectOf(root)).isEqualTo("Zqp Nhãn");
        assertThat(update("zqpdev", root, "zqp dự án")).isEqualTo("Đã cập nhật công việc thành công!"
                + " Việc thuộc dự án \"Zqp Dự án\" nên thành viên dự án đó sẽ thấy việc này.");
        assertThat(update("zqpdev", root, "zqp dự án")).as("không đổi dự án thì không nhắc lại").isEqualTo("Đã cập nhật công việc thành công!");
    }

    @Test
    void creatingTaskInForeignProjectSaysWhoWillSeeIt() throws Exception {
        String note = "Việc thuộc dự án \"Zqp Dự án\" nên thành viên dự án đó sẽ thấy việc này.";
        for (String[] c : new String[][]{{"zqpout", "ZQP dự án", " " + note}, {"zqpmem", "Zqp Dự án", ""}, {"zqpout", "Zqp Nhãn", ""}}) {
            as(c[0], "ROLE_IT", post("/work-reports/create").param("taskTitle", "ZqpMoi").param("projectName", c[1]))
                    .andExpect(flash().attribute("successMessage", "Đã tạo nhiệm vụ thành công!" + c[2]));
        }
    }

    // ===== Danh sách: đổi người phụ trách, form sửa =====

    @Test
    void listLetsManagersReassignAndHasNoHardCodedProjects() throws Exception {
        MockHttpServletRequestBuilder list = get("/work-reports").param("view", "list");
        for (String[] who : new String[][]{{"zqppo", "true"}, {"zqpsm", "true"}, {"zqpdev", "true"}, {"zqpmem", ""}}) {
            String page = as(who[0], list).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(page).contains("ZqpGoc").doesNotContain("Hệ thống Helpdesk v2", "Nâng cấp Hạ tầng Mạng");
            if (who[1].isEmpty()) assertThat(page).doesNotContain("data-can-reassign=\"").contains("title=\"Chỉ người tạo việc hoặc Product Owner");
            else assertThat(page).contains("data-can-reassign=\"true\"", "title=\"Đổi người phụ trách\"");
        }
        // PO sửa được nhưng không xoá được việc người khác tạo
        assertThat(as("zqppo", list).andReturn().getResponse().getContentAsString()).doesNotContain("/work-reports/delete/" + root.getId());
    }
}

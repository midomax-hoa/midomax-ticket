package vn.midomax.helpdesk;

import jakarta.persistence.EntityManager;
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
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Biên bản cuối sprint: quyền từng vai trò, trạng thái sprint / dự án, bản cũ bị từ chối, trang hiện gì. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkSprintNotesTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkProjectService projects;
    @Autowired private WorkSprintService sprints;
    @Autowired private WorkSprintNotesService notes;
    @Autowired private WorkSprintRepository sprintRepo;
    @Autowired private AppUserRepository users;
    @Autowired private WorkReportRepository reports;
    @Autowired private EntityManager em;
    @MockitoBean private GraphEmailService graphEmailService; // không bao giờ gọi Microsoft

    private Long id, sprint, planned;

    @BeforeEach
    void setUp() {
        String[][] people = {{"ynpo", "Lê Văn Chủ"}, {"ynsm", "Đỗ Thị Dẫn"}, {"ynmem", "Phạm Văn Làm"},
                {"ynout", "Vũ Văn Ngoài"}, {"ynadmin", "Hồ Thị Quản"}};
        for (String[] p : people) users.save(new AppUser(p[0] + "@midomax.vn", p[1], "ROLE_USER"));
        id = projects.create("Yn Dự án", WorkProjectService.Charter.EMPTY, "ynpo", false).getId();
        projects.addMember(id, "ynsm", WorkProjectRole.SCRUM_MASTER, "ynpo", false);
        projects.addMember(id, "ynmem", WorkProjectRole.MEMBER, "ynpo", false);
        sprint = sprint("Yn Chặng 1");
        planned = sprint("Yn Chặng 2");
        sprints.start(id, sprint, "ynpo");
    }

    private Long sprint(String name) {
        return sprints.create(id, new WorkSprintService.Form(name, null, LocalDate.now(), LocalDate.now().plusDays(3)), "ynpo").getId();
    }

    private Long task(String title, String status) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName("Yn Dự án");
        r.setAssignee("ynpo");
        r.setCreatedBy("ynpo");
        r.setStatus(status);
        r.setProgressPercentage("COMPLETED".equals(status) ? 100 : 0);
        return reports.saveAndFlush(r).getId();
    }

    private static WorkSprintNotesService.Form form(String review) {
        return new WorkSprintNotesService.Form(review, null, "  ", null);
    }

    private WorkSprint reload() {
        em.flush();
        em.clear();
        return sprintRepo.findById(sprint).orElseThrow();
    }

    @Test
    void onlyPoAndScrumMasterWrite() {
        notes.save(id, sprint, 0, form("Yn xong"), "ynsm@midomax.vn");
        assertThat(reload()).extracting(WorkSprint::getReviewNote, WorkSprint::getRetroImprove, WorkSprint::getNotesBy, WorkSprint::getNotesVersion)
                .containsExactly("Yn xong", null, "ynsm", 1);
        for (String[] who : new String[][]{{"ynmem", "403"}, {"ynout", "404"}, {"ynadmin", "404"}}) {
            assertThatThrownBy(() -> notes.save(id, sprint, 1, form("x"), who[0]))
                    .isInstanceOf(ResponseStatusException.class).hasMessageContaining(who[1]);
        }
        assertThat(reload().getReviewNote()).isEqualTo("Yn xong");
    }

    @Test
    void plannedSprintAndClosedProjectAreRefused() {
        assertThatThrownBy(() -> notes.save(id, planned, 0, form("x"), "ynpo")).hasMessageContaining("chưa bắt đầu");
        projects.setClosed(id, true, "ynpo", false);
        assertThatThrownBy(() -> notes.save(id, sprint, 0, form("x"), "ynpo")).hasMessageContaining("Dự án đã đóng");
    }

    @Test
    void closedSprintTakesNotesAndKeepsItsNumbers() {
        sprints.addTasks(sprint, List.of(task("YnXong", "COMPLETED"), task("YnDo", "PROGRESS")), "ynpo");
        sprints.close(id, sprint, WorkSprintService.TO_NONE, "ynpo");
        WorkSprint closed = reload();
        assertThat(closed).extracting(WorkSprint::getClosedDone, WorkSprint::getClosedTotal).containsExactly(1, 2);
        notes.save(id, sprint, 0, new WorkSprintNotesService.Form(null, "Tốt", "Cần", "Làm\r\ntiếp"), "ynpo");
        assertThat(reload()).extracting(WorkSprint::getStatus, WorkSprint::getName, WorkSprint::getClosedDone,
                        WorkSprint::getClosedTotal, WorkSprint::getClosedAt, WorkSprint::getRetroActions)
                .containsExactly(WorkSprint.CLOSED, closed.getName(), closed.getClosedDone(), closed.getClosedTotal(),
                        closed.getClosedAt(), "Làm\ntiếp");
        assertThatThrownBy(() -> sprints.update(id, sprint, new WorkSprintService.Form("Đổi", null, null, null), "ynpo"))
                .hasMessageContaining("đã đóng");
    }

    @Test
    void staleVersionBlankAndTooLong() {
        assertThatThrownBy(() -> notes.save(id, sprint, 0, form(" "), "ynpo")).hasMessageContaining("ít nhất một ô");
        assertThatThrownBy(() -> notes.save(id, sprint, 0, form("x".repeat(5001)), "ynpo")).hasMessageContaining("5000");
        notes.save(id, sprint, 0, form("x".repeat(5000)), "ynpo");
        for (Integer old : new Integer[]{0, null}) {
            assertThatThrownBy(() -> notes.save(id, sprint, old, form("đè"), "ynsm")).hasMessageContaining("Có người vừa sửa");
        }
        assertThat(reload().getReviewNote()).hasSize(5000);
        // Xoá hết chữ = bỏ biên bản
        notes.save(id, sprint, 1, form(""), "ynsm");
        assertThat(reload()).extracting(WorkSprint::getReviewNote, WorkSprint::getNotesAt, WorkSprint::getNotesBy, WorkSprint::getNotesVersion)
                .containsExactly(null, null, null, 2);
    }

    // ===== Qua trang thật =====

    private ResultActions as(String handle, MockHttpServletRequestBuilder req) throws Exception {
        return as(handle, "ROLE_IT", req);
    }

    private ResultActions as(String handle, String role, MockHttpServletRequestBuilder req) throws Exception {
        String email = handle + "@midomax.vn";
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "email", email, "preferred_username", email));
        return mockMvc.perform(req.with(oidcLogin().oidcUser(new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority(role)), token, "preferred_username"))));
    }

    private String html(String handle, MockHttpServletRequestBuilder req) throws Exception {
        return as(handle, req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private MockHttpServletRequestBuilder tab() {
        return get("/work-reports/projects/" + id).param("tab", "sprint");
    }

    @Test
    void pageShowsMinutesPerRole() throws Exception {
        String empty = html("ynpo", tab());
        assertThat(empty).contains("Ghi biên bản", "id=\"wpSprintNotes" + sprint + "\"")
                .doesNotContain("wpSprintNotes" + planned, "Sửa biên bản");
        assertThat(html("ynmem", tab())).doesNotContain("Ghi biên bản", "Biên bản cuối sprint", "wpSprintNotes");

        String url = "/work-reports/projects/" + id + "/sprints/" + sprint + "/notes";
        as("ynsm", post(url).param("version", "0").param("reviewNote", "<script>yn()</script>"))
                .andExpect(redirectedUrl("/work-reports/projects/" + id + "?tab=sprint"))
                .andExpect(flash().attributeExists("successMessage"));
        String member = html("ynmem", tab());
        assertThat(member).contains("Biên bản cuối sprint", "Kết quả review", "&lt;script&gt;yn()&lt;/script&gt;", "Người ghi: Đỗ Thị Dẫn")
                .doesNotContain("<script>yn()", "Điều làm tốt", "Sửa biên bản", "wpSprintNotes");
        // Tài khoản chỉ được nằm trong giá trị gửi lên (ô chọn người làm), không nằm trong chữ người dùng đọc
        assertThat(member.replaceAll("value=\"[^\"]*\"", "")).doesNotContain("ynsm");
        assertThat(html("ynpo", tab())).contains("Sửa biên bản");
        as("ynmem", post(url).param("version", "1").param("reviewNote", "x")).andExpect(status().isForbidden());

        // Admin ngoài dự án mở được trang nhưng không thấy biên bản
        assertThat(as("ynadmin", "ROLE_ADMIN", tab()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .contains("Bạn không ở trong dự án này").doesNotContain("Biên bản cuối sprint", "yn()", "wpSprintNotes");

        as("ynsm", post(url).param("version", "1").param("reviewNote", ""))
                .andExpect(flash().attribute("successMessage", "Đã xoá biên bản của \"Yn Chặng 1\"."));
        notes.save(id, sprint, 2, form("Ghi lại"), "ynsm");

        projects.setClosed(id, true, "ynpo", false);
        assertThat(html("ynpo", tab())).contains("Biên bản cuối sprint").doesNotContain("Sửa biên bản", "wpSprintNotes", "chưa được lưu");
        Map<String, Object> refused = as("ynsm", post(url).param("version", "3").param("retroGood", "Chữ lúc dự án đóng"))
                .andExpect(flash().attributeExists("errorMessage", "sprintNotesForm")).andReturn().getFlashMap();
        assertThat(html("ynsm", tab().flashAttrs(refused))).contains("chưa được lưu", "Chữ lúc dự án đóng")
                .doesNotContain("wpSprintNotes");
    }

    @Test
    void failedSaveKeepsTypedTextAndOldVersion() throws Exception {
        notes.save(id, sprint, 0, form("Bản của người khác"), "ynpo");
        String url = "/work-reports/projects/" + id + "/sprints/" + sprint + "/notes";
        Map<String, Object> flash = as("ynsm", post(url).param("version", "0").param("retroGood", "Chữ đang gõ"))
                .andExpect(flash().attributeExists("errorMessage", "sprintNotesForm")).andReturn().getFlashMap();
        String page = html("ynsm", tab().flashAttrs(flash));
        assertThat(page).containsOnlyOnce("data-wp-open=\"true\"")
                .contains("Chữ đang gõ", "Có người vừa sửa", "name=\"version\" value=\"0\"", "Bản của người khác");
    }
}

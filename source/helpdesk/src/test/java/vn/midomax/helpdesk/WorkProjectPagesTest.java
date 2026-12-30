package vn.midomax.helpdesk;

import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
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

/** Trang Dự án: xem / ghi theo vai trò, escape điều lệ, link nguy hiểm, nút Lập dự án, không lộ tài khoản. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkProjectPagesTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkProjectService projects;
    @Autowired private WorkReportRepository reports;
    @Autowired private AppUserRepository users;
    @Autowired private NotificationRepository notifications;
    @Autowired private WorkProjectPageViewBuilder views;
    @Autowired private WorkSprintRepository sprints;
    @Autowired private EntityManager em;
    @MockitoBean private GraphEmailService graphEmailService; // không bao giờ gọi Microsoft

    private Long id;

    @BeforeEach
    void setUp() {
        String[][] people = {{"qzpo", "Lê Văn Chủ"}, {"qzsm", "Trần Thị Nhịp"}, {"qzmem", "Phạm Văn Làm"},
                {"qznew", "Đỗ Thị Mới"}, {"qzout", "Vũ Văn Ngoài"}, {"qzadmin", "Hồ Thị Quản"}};
        for (String[] p : people) users.save(new AppUser(p[0] + "@midomax.vn", p[1], "ROLE_USER"));
        id = projects.create("Qz Dự án", WorkProjectService.Charter.EMPTY, "qzpo", false).getId();
        projects.addMember(id, "qzsm", WorkProjectRole.SCRUM_MASTER, "qzpo", false);
        projects.addMember(id, "qzmem", WorkProjectRole.MEMBER, "qzpo", false);
    }

    // Người ngoài dùng ROLE_IT để qua được lớp chặn phân hệ mà vẫn không có quyền gì trong dự án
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

    private String html(String handle, String role, String url) throws Exception {
        return as(handle, role, get(url)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String url(String tab) {
        return "/work-reports/projects/" + id + "?tab=" + tab;
    }

    private MockHttpServletRequestBuilder charter() {
        return post("/work-reports/projects/" + id + "/charter");
    }

    private void task(String project, String owner) {
        WorkReport r = new WorkReport();
        r.setTaskTitle("Qz việc " + project);
        r.setProjectName(project);
        r.setAssignee("qzmem");
        r.setCreatedBy(owner);
        reports.saveAndFlush(r);
    }

    @Test
    void everyMemberReadsAllTabsButOnlyPoGetsEditControls() throws Exception {
        for (String who : new String[]{"qzpo", "qzsm", "qzmem"}) {
            for (String tab : new String[]{"charter", "members", "sprint", "meetings"}) {
                String page = html(who, "ROLE_USER", url(tab));
                assertThat(page).contains("Qz Dự án");
                if (!who.equals("qzpo")) {
                    assertThat(page).doesNotContain("Sửa điều lệ").doesNotContain("data-wp-picker").doesNotContain("wpRenameModal\"");
                }
            }
        }
        assertThat(html("qzpo", "ROLE_USER", url("charter"))).contains("Sửa điều lệ", "wpRenameModal", "Đóng dự án");
        assertThat(html("qzpo", "ROLE_USER", url("members"))).contains("data-wp-picker", "Đỗ Thị Mới");
    }

    /** Trang Dự án là một tab của Theo dõi công việc: cùng khung, cùng hàng tab, cùng bộ đếm với trang Bảng. */
    @Test
    void projectPagesKeepTheFrameOfTaskTracking() throws Exception {
        task("Qz Dự án", "qzpo");
        String board = html("qzmem", "ROLE_USER", "/work-reports?view=board");
        for (String path : new String[]{"/work-reports/projects", url("charter"), url("members"), url("sprint"), url("daily"), url("meetings")}) {
            String page = html("qzmem", "ROLE_USER", path);
            assertThat(tabNames(page)).as(path).isEqualTo(tabNames(board)).hasSize(7);
            assertThat(page).as(path).containsPattern("href=\"/work-reports/projects\"[^>]*class=\"active\"")
                    .contains("<b>1</b> việc đang giao cho Phạm Văn Làm").doesNotContain("wrPinView");
        }
        assertThat(board).contains("wrPinView", "<b>1</b> việc đang giao cho Phạm Văn Làm")
                .doesNotContainPattern("href=\"/work-reports/projects\"[^>]*class=\"active\"");
        // Mở tab khác từ trang Dự án thì không dính bộ lọc nào
        assertThat(html("qzmem", "ROLE_USER", url("sprint"))).contains("view=list&amp;assignee=ALL&amp;project=ALL&amp;status=ALL&amp;dateFilter=ALL");
    }

    private static List<String> tabNames(String page) {
        int from = page.indexOf("<nav class=\"wr-tabs\"");
        return java.util.regex.Pattern.compile("</i>([^<]+)").matcher(page.substring(from, page.indexOf("</nav>", from))).results()
                .map(m -> m.group(1).trim()).filter(s -> !s.isEmpty()).toList();
    }

    @Test
    void outsiderIsSentBackAndCannotWrite() throws Exception {
        as("qzout", get(url("charter"))).andExpect(redirectedUrl("/work-reports/projects"))
                .andExpect(flash().attributeExists("errorMessage"));
        assertThat(html("qzout", "ROLE_IT", "/work-reports/projects")).doesNotContain("Qz Dự án");
        for (String who : new String[]{"qzout", "qzsm", "qzmem"}) {
            as(who, charter().param("goal", "hack")).andExpect(status().isForbidden());
            as(who, post("/work-reports/projects/" + id + "/rename").param("name", "Qz khác")).andExpect(status().isForbidden());
            as(who, post("/work-reports/projects/" + id + "/close").param("closed", "true")).andExpect(status().isForbidden());
            as(who, post("/work-reports/projects/" + id + "/members").param("handle", "qznew").param("role", "PO"))
                    .andExpect(status().isForbidden());
            as(who, post("/work-reports/projects/" + id + "/members/role").param("handle", "qzmem").param("role", "PO"))
                    .andExpect(status().isForbidden());
            as(who, post("/work-reports/projects/" + id + "/members/remove").param("handle", "qzpo"))
                    .andExpect(status().isForbidden());
        }
        assertThat(projects.members(id)).hasSize(3);
        assertThat(projects.find(id).getGoal()).isNull();
    }

    @Test
    void poEditsCharterAndMembers() throws Exception {
        as("qzpo", charter().param("goal", "Mục tiêu A").param("startDate", "2027-01-05").param("endDate", "2027-02-01")
                .param("charterUrl", "https://example.com/dieu-le"))
                .andExpect(redirectedUrl(url("charter"))).andExpect(flash().attributeExists("successMessage"));
        assertThat(projects.find(id).getGoal()).isEqualTo("Mục tiêu A");
        assertThat(html("qzmem", "ROLE_USER", url("charter")))
                .contains("05/01/2027", "href=\"https://example.com/dieu-le\"", "rel=\"noopener\"");

        as("qzpo", post("/work-reports/projects/" + id + "/members").param("handle", "qznew").param("role", "MEMBER"))
                .andExpect(redirectedUrl(url("members")));
        assertThat(projects.roleOf(id, "qznew")).isEqualTo(WorkProjectRole.MEMBER);
        as("qzpo", post("/work-reports/projects/" + id + "/members/role").param("handle", "qznew").param("role", "SCRUM_MASTER"));
        assertThat(projects.roleOf(id, "qznew")).isEqualTo(WorkProjectRole.SCRUM_MASTER);
        as("qzpo", post("/work-reports/projects/" + id + "/members/remove").param("handle", "qznew"));
        assertThat(projects.roleOf(id, "qznew")).isNull();
    }

    @Test
    void adminOutsideProjectConfiguresButSeesNoTasks() throws Exception {
        task("Qz Dự án", "qzmem");
        assertThat(html("qzadmin", "ROLE_ADMIN", "/work-reports/projects")).contains("Qz Dự án").doesNotContain("Qz việc", "Xong 0/1");
        assertThat(html("qzadmin", "ROLE_ADMIN", url("charter")))
                .contains("Sửa điều lệ").doesNotContain("Xem Bảng của dự án", "Qz việc");
        as("qzadmin", "ROLE_ADMIN", charter().param("goal", "Admin sửa")).andExpect(redirectedUrl(url("charter")));
        assertThat(projects.find(id).getGoal()).isEqualTo("Admin sửa");
    }

    @Test
    void charterTextIsEscaped() throws Exception {
        as("qzpo", charter().param("goal", "<script>alert(1)</script>").param("risks", "</textarea><img src=x>"));
        for (String page : new String[]{html("qzmem", "ROLE_USER", url("charter")),
                html("qzpo", "ROLE_USER", url("charter") + "&edit=true")}) {
            assertThat(page).doesNotContain("<script>alert(1)", "<img src=x>").contains("&lt;script&gt;alert(1)");
        }
    }

    @Test
    void dangerousCharterLinkIsRefusedAndTypedTextKept() throws Exception {
        as("qzpo", charter().param("goal", "Giữ lại").param("charterUrl", "javascript:alert(1)"))
                .andExpect(flash().attributeExists("errorMessage", "charterForm"));
        assertThat(projects.find(id).getCharterUrl()).isNull();
    }

    @Test
    void setUpButtonOnlyWhenCreateIsAllowed() throws Exception {
        task("Qz Của tôi", "qzmem");
        task("Qz Của người khác", "qzpo");
        task("Dự án chung", "qzmem");
        String page = html("qzmem", "ROLE_USER", "/work-reports/projects");
        assertThat(page).contains("Qz Của tôi", "Qz Của người khác", "Nhờ Admin lập");
        assertThat(page).contains("name=\"name\" value=\"Qz Của tôi\"")
                .doesNotContain("value=\"Qz Của người khác\"", "value=\"Dự án chung\"");

        as("qzmem", "ROLE_USER", post("/work-reports/projects").param("name", "Qz Của người khác"))
                .andExpect(flash().attributeExists("errorMessage", "createName"));
        assertThat(projects.findByName("Qz Của người khác")).isNull();
        as("qzmem", "ROLE_USER", post("/work-reports/projects").param("name", "Qz Của tôi"));
        assertThat(projects.findByName("Qz Của tôi")).isNotNull();
    }

    /** Tài khoản chỉ được nằm trong giá trị gửi lên (value="…"), không nằm trong chữ người dùng đọc. */
    @Test
    void pagesShowFullNamesNotAccounts() throws Exception {
        for (String path : new String[]{"/work-reports/projects", url("charter"), url("members")}) {
            String page = html("qzpo", "ROLE_USER", path);
            String main = page.substring(page.indexOf("id=\"main-content\""));
            assertThat(main.replaceAll("value=\"[^\"]*\"", "")).doesNotContain("qzpo", "qzsm", "qzmem", "qznew");
        }
        assertThat(html("qzpo", "ROLE_USER", url("members"))).contains("Lê Văn Chủ", "Trần Thị Nhịp", "Phạm Văn Làm");
    }

    // ===== Chuông khi Admin bắt đầu thấy việc của dự án =====

    private List<Notification> bells(String handle) {
        em.flush();
        return notifications.findTop20ByRecipientInOrderByCreatedAtDesc(List.of(handle));
    }

    @Test
    void adminAddingSelfIsAnnouncedToOwners() throws Exception {
        String members = "/work-reports/projects/" + id + "/members";
        as("qzadmin", "ROLE_ADMIN", post(members).param("handle", "qznew").param("role", "PO"));
        assertThat(bells("qzpo")).as("thêm người khác thì PO không cần chuông").isEmpty();
        as("qzadmin", "ROLE_ADMIN", post(members).param("handle", "qzadmin").param("role", "MEMBER"));
        for (String po : new String[]{"qzpo", "qznew"}) {
            assertThat(bells(po)).filteredOn(n -> n.getMessage().contains("tự thêm mình")).singleElement()
                    .satisfies(n -> assertThat(n.getMessage()).contains("Hồ Thị Quản", "Qz Dự án", "Thành viên").doesNotContain("qzadmin"));
        }
        for (String other : new String[]{"qzsm", "qzmem", "qzadmin"}) assertThat(bells(other)).as(other).isEmpty();
    }

    @Test
    void adminSettingUpProjectOverExistingTasksTellsTheirCreators() throws Exception {
        for (String owner : new String[]{"qzmem", "qzmem", "qzpo", "qzadmin"}) task("Qz Tên cũ", owner);
        task("Qz Tên khác", "qzout");
        as("qzadmin", "ROLE_ADMIN", post("/work-reports/projects").param("name", "QZ tên cũ"));
        assertThat(projects.roleOf(projects.findByName("Qz Tên cũ").getId(), "qzadmin")).isEqualTo(WorkProjectRole.PO);
        for (String creator : new String[]{"qzmem", "qzpo"}) {
            assertThat(bells(creator)).as(creator).singleElement().satisfies(n -> {
                assertThat(n.getMessage()).contains("Hồ Thị Quản", "QZ tên cũ");
                assertThat(n.getLinkUrl()).isEqualTo("/work-reports");
            });
        }
        assertThat(bells("qzadmin")).isEmpty();
        assertThat(bells("qzout")).isEmpty();
    }

    // ===== Danh sách dự án =====

    private long statementsForCards(List<WorkProject> list) {
        em.flush();
        em.clear();
        Statistics stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        boolean was = stats.isStatisticsEnabled();
        stats.setStatisticsEnabled(true);
        long before = stats.getPrepareStatementCount();
        try {
            assertThat(views.cards(list, "qzpo", List.of(), WorkReportPeopleNames.of(List.of()))).hasSameSizeAs(list);
            return stats.getPrepareStatementCount() - before;
        } finally {
            stats.setStatisticsEnabled(was);
        }
    }

    @Test
    void cardsDoNotQueryPerProject() {
        WorkSprint running = new WorkSprint();
        running.setProjectId(id);
        running.setName("Qz Chặng");
        running.setStatus(WorkSprint.ACTIVE);
        sprints.save(running);
        List<WorkProject> all = new java.util.ArrayList<>(List.of(projects.find(id)));
        for (int i = 0; i < 5; i++) all.add(projects.create("Qz Thêm " + i, WorkProjectService.Charter.EMPTY, "qzsm", false));

        assertThat(statementsForCards(all.subList(0, 1))).isEqualTo(2);
        assertThat(statementsForCards(all)).isEqualTo(2);
        List<WorkProjectPageViewBuilder.Card> cards = views.cards(all, "qzpo", List.of(), WorkReportPeopleNames.of(users.findAll()));
        assertThat(cards.get(0)).extracting(WorkProjectPageViewBuilder.Card::myRole, WorkProjectPageViewBuilder.Card::owners,
                        WorkProjectPageViewBuilder.Card::scrumMasters, WorkProjectPageViewBuilder.Card::memberCount, WorkProjectPageViewBuilder.Card::activeSprint)
                .containsExactly(WorkProjectRole.PO, "Lê Văn Chủ", "Trần Thị Nhịp", 3, "Qz Chặng");
        assertThat(cards.get(1)).extracting(WorkProjectPageViewBuilder.Card::myRole, WorkProjectPageViewBuilder.Card::owners, WorkProjectPageViewBuilder.Card::activeSprint)
                .containsExactly(null, "Trần Thị Nhịp", null);
        assertThat(views.cards(List.of(), "qzpo", List.of(), WorkReportPeopleNames.of(List.of()))).isEmpty();
    }
}

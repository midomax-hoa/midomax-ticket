package vn.midomax.helpdesk;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Giao việc cho người khác thì gửi đúng một mail; tự giao, đổi mục khác hay tắt cờ thì không gửi. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkAssignMailTest {

    private static final String AN = "zqmail.an@midomax.vn";
    private static final String BINH = "zqmail.binh@midomax.vn";

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository repo;
    @Autowired private AppUserRepository users;
    @Autowired private NotificationRepository notifications;
    @Autowired private EmployeeRepository employees;
    @Autowired private MailDispatcher mailDispatcher;
    @Autowired private WorkMailService workMailService;
    @MockitoBean private GraphEmailService graphEmailService; // không bao giờ gọi Microsoft

    @BeforeEach
    void setUp() {
        save("zqmail.sep@midomax.vn", "Zq Trần Sếp");
        save(AN, "Zq Lê An");
        save(BINH, "Zq Phạm Bình");
    }

    private void save(String email, String fullName) {
        AppUser user = new AppUser(email, fullName, "ROLE_IT");
        user.setDepartment("ITD"); // phân hệ mở theo phòng ban
        users.save(user);
    }

    @AfterEach
    void tearDown() {
        mailDispatcher.awaitTicketMails();
        ReflectionTestUtils.setField(workMailService, "enabled", true);
    }

    /** zqmail.sep thao tác. */
    private void send(MockHttpServletRequestBuilder request) throws Exception {
        String email = "zqmail.sep@midomax.vn";
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-zqmail.sep", "name", "zqmail.sep", "email", email));
        mockMvc.perform(request.with(oidcLogin().oidcUser(
                new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_IT")), token, "name"))));
        mailDispatcher.awaitTicketMails();
    }

    private WorkReport task(String assignee) {
        WorkReport r = new WorkReport();
        r.setTaskTitle("ZqCha");
        r.setProjectName("ZqDuAn");
        r.setAssignee(assignee);
        r.setCreatedBy("zqmail.sep");
        r.setStatus("PROGRESS");
        return repo.save(r);
    }

    /** Đúng một mail, đúng người nhận; trả về nội dung. */
    private String onlyMailTo(String email) {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(graphEmailService).sendEmail(eq(email), anyString(), body.capture());
        verifyNoMoreInteractions(graphEmailService);
        return body.getValue();
    }

    @Test
    void taoViecGiaoNguoiKhacGuiMotMailVaEscapeChuNguoiDung() throws Exception {
        send(post("/work-reports/create").param("taskTitle", "<script>x</script>\r\nZq")
                .param("projectName", "Zq <b>").param("assignee", "zqmail.an").param("dueDateStr", "2030-05-20 17:00"));
        ArgumentCaptor<String> subject = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(graphEmailService).sendEmail(eq(AN), subject.capture(), body.capture());
        verifyNoMoreInteractions(graphEmailService);
        Long id = repo.findByAssigneeOrderByUpdatedAtDesc("zqmail.an").get(0).getId();
        assertThat(subject.getValue()).doesNotContain("\r", "\n");
        assertThat(body.getValue())
                .contains("&lt;script&gt;x&lt;/script&gt;", "Zq &lt;b&gt;", "Zq Trần Sếp", "20/05/2030 17:00",
                        "/work-reports/open/" + id)
                .doesNotContain("<script>", "Zq <b>");
    }

    @Test
    void chuyenNguoiPhuTrachGuiChoNguoiMoi() throws Exception {
        Long id = task("zqmail.an").getId();
        send(post("/work-reports/update-inline").param("id", id.toString()).param("assignee", "zqmail.binh"));
        onlyMailTo(BINH);

        clearInvocations(graphEmailService);
        send(post("/work-reports/update").param("id", id.toString()).param("assignee", "zqmail.an"));
        onlyMailTo(AN);
    }

    @Test
    void doiTrangThaiHayGiuNguyenNguoiLamThiKhongGui() throws Exception {
        Long id = task("zqmail.an").getId();
        send(post("/work-reports/update-inline").param("id", id.toString()).param("status", "TESTING"));
        send(post("/work-reports/update").param("id", id.toString()).param("assignee", "zqmail.an")
                .param("watchers", "zqmail.binh"));
        verifyNoInteractions(graphEmailService);
    }

    @Test
    void taoViecConGuiMotMailCoTenViecCha() throws Exception {
        Long parentId = task("zqmail.sep").getId();
        send(post("/work-reports/api/create-subtask").param("parentId", parentId.toString())
                .param("taskTitle", "ZqCon").param("assignee", "zqmail.an"));
        assertThat(onlyMailTo(AN)).contains("ZqCon", "ZqCha");
    }

    @Test
    void checklistCoNguoiGuiMotMail() throws Exception {
        Long parentId = task("zqmail.sep").getId();
        send(post("/work-reports/subtasks/add").param("workReportId", parentId.toString())
                .param("title", "ZqBuoc").param("assignee", "zqmail.binh"));
        assertThat(onlyMailTo(BINH)).contains("ZqBuoc", "ZqCha", "/work-reports/open/" + parentId);
    }

    @Test
    void taoNhanhCoCaChuongVaMail() throws Exception {
        send(post("/work-reports/api/quick-create").param("taskTitle", "ZqNhanh").param("assignee", "zqmail.an"));
        onlyMailTo(AN);
        assertThat(notifications.findTop20ByRecipientInOrderByCreatedAtDesc(List.of("zqmail.an"))).hasSize(1);
    }

    @Test
    void tuGiaoChoMinhThiKhongGui() throws Exception {
        send(post("/work-reports/create").param("taskTitle", "ZqTu"));
        send(post("/work-reports/api/quick-create").param("taskTitle", "ZqTu2"));
        send(post("/work-reports/subtasks/add").param("workReportId", task("zqmail.sep").getId().toString())
                .param("title", "ZqTu3").param("assignee", "zqmail.sep"));
        verifyNoInteractions(graphEmailService);
    }

    @Test
    void goMailNgoaiVaoOPhuTrachThiKhongGuiRaNgoai() throws Exception {
        send(post("/work-reports/create").param("taskTitle", "ZqNgoai").param("assignee", "zqmail.la@gmail.com"));
        verifyNoInteractions(graphEmailService);
    }

    @Test
    void tatCoThiKhongGuiNhungVanLuu() throws Exception {
        ReflectionTestUtils.setField(workMailService, "enabled", false);
        send(post("/work-reports/create").param("taskTitle", "ZqTat").param("assignee", "zqmail.an"));
        verifyNoInteractions(graphEmailService);
        assertThat(repo.findByAssigneeOrderByUpdatedAtDesc("zqmail.an")).hasSize(1);
    }

    /** Mã nhân viên chưa có tài khoản: hồ sơ chỉ có mail riêng thì không gửi, có mail công ty thì gửi. */
    @Test
    void maNhanVienChiCoMailRiengThiKhongGui() throws Exception {
        Employee e = new Employee();
        e.setEmployeeCode("ZQ99871");
        e.setFullName("Zq Không Tài Khoản");
        e.setPersonalEmail("zqmail.rieng@gmail.com");
        employees.saveAndFlush(e);
        send(post("/work-reports/create").param("taskTitle", "ZqMa").param("assignee", "ZQ99871"));
        verifyNoInteractions(graphEmailService);

        e.setCompanyEmail("Zqmail.CongTy@Midomax.vn");
        employees.saveAndFlush(e);
        send(post("/work-reports/create").param("taskTitle", "ZqMa2").param("assignee", "ZQ99871"));
        verify(graphEmailService).sendEmail(eq("Zqmail.CongTy@Midomax.vn"), anyString(), anyString());
    }
}

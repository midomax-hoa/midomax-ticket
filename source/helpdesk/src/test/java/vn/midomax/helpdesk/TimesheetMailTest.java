package vn.midomax.helpdesk;

import org.junit.jupiter.api.AfterEach;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Gửi mail bảng công ở nền: trạng thái từng người, không gửi trùng, gửi lại đúng người cần gửi.
 * Không đặt @Transactional vì worker chạy ở thread khác phải đọc được dữ liệu đã commit.
 */
@SpringBootTest(properties = "app.mail.timesheet-delay-ms=0")
@AutoConfigureMockMvc
class TimesheetMailTest {

    private static final String TOKEN = "zqmailts";
    private static final String HR = "zqmailts.hr@midomax.vn";
    private static final String A = "zqmailts.a@midomax.vn";
    private static final String B = "zqmailts.b@midomax.vn";
    private static final String PERIOD = "2026-11";

    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private AttendanceRecordRepository recordRepository;
    @Autowired private TimesheetMailStatusRepository statusRepository;
    @Autowired private TimesheetMailWorker worker;
    @Autowired private MailDispatcher mailDispatcher;
    @MockitoBean private GraphEmailService graphEmailService;

    private final List<AppUser> users = new ArrayList<>();
    private final List<AttendanceRecord> records = new ArrayList<>();
    private final CountDownLatch release = new CountDownLatch(1);
    private AppUser a;
    private AppUser b;

    @BeforeEach
    void setUp() {
        a = user(A, "Zq An", "ZQTS1");
        b = user(B, "Zq Bình", "ZQTS2");
        user("zqmailts.local", "Zq Cục Bộ", "ZQTS3"); // tài khoản local: không phải địa chỉ mail
    }

    @AfterEach
    void donDuLieu() {
        release.countDown();
        awaitMails();
        statusRepository.deleteAll(statusRepository.findByPeriod(PERIOD));
        recordRepository.deleteAll(records);
        appUserRepository.deleteAll(users);
    }

    private AppUser user(String email, String name, String code) {
        AppUser u = new AppUser(email, name + " " + TOKEN, "ROLE_USER");
        u.setEmployeeCode(code);
        u = appUserRepository.save(u);
        users.add(u);
        return u;
    }

    private void record(String code, int day, String status, double workDays) {
        AttendanceRecord r = new AttendanceRecord();
        r.setEmployeeCode(code);
        r.setWorkDate(LocalDate.of(2026, 11, day));
        r.setStatus(status);
        r.setWorkDays(workDays);
        records.add(recordRepository.save(r));
    }

    private static RequestPostProcessor login(String email, String role) {
        OidcIdToken token = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", email, "name", email, "email", email));
        return oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority(role)), token, "email"));
    }

    /** Bấm gửi, trả về câu thông báo. */
    private String send(String... params) {
        try {
            var request = post("/attendance/timesheet/send-mail").with(login(HR, "ROLE_ADMIN"))
                    .param("month", "11").param("year", "2026").param("search", TOKEN);
            for (int i = 0; i < params.length; i += 2) request.param(params[i], params[i + 1]);
            return (String) mockMvc.perform(request).andReturn().getFlashMap().get("successMessage");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void blockGraph(CountDownLatch entered) {
        doAnswer(call -> {
            entered.countDown();
            release.await(20, TimeUnit.SECONDS);
            return null;
        }).when(graphEmailService).sendEmailFrom(anyString(), anyString(), anyString(), anyString());
    }

    private Map<Long, TimesheetMailStatus> statuses() {
        return statusRepository.findByPeriod(PERIOD).stream()
                .collect(Collectors.toMap(TimesheetMailStatus::getUserId, s -> s));
    }

    private void awaitMails() {
        mailDispatcher.awaitBulkMails();
        mailDispatcher.awaitTicketMails(); // gửi riêng một người đi làn mail lẻ
    }

    private void verifySent(String to, int count) {
        awaitMails();
        verify(graphEmailService, times(count)).sendEmailFrom(nullable(String.class), eq(to), anyString(), anyString());
    }

    @Test
    void traTrangNgayKhiGraphTreoVaTrangThaiDiTuChoGuiDenDaGui() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        blockGraph(entered);

        String message = send();
        assertThat(message).isEqualTo("Đang gửi nền bảng công tháng 11/2026 cho 2 nhân viên. 1 người chưa có email.");
        assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();
        assertThat(statuses().values()).extracting(TimesheetMailStatus::getStatus)
                .containsExactlyInAnyOrder(TimesheetMailStatus.Status.SENDING, TimesheetMailStatus.Status.QUEUED);

        // Bấm lần nữa (cả gửi một người) khi đang chạy: không gửi trùng
        assertThat(send()).startsWith("Không có mail nào cần gửi").contains("2 người đang được gửi");
        assertThat(send("employeeCode", "ZQTS1", "userId", a.getId().toString())).contains("1 người đang được gửi");

        String page = mockMvc.perform(get("/attendance/timesheet").with(login(HR, "ROLE_ADMIN"))
                        .param("month", "11").param("year", "2026").param("search", TOKEN))
                .andReturn().getResponse().getContentAsString();
        assertThat(page).contains("Đang gửi mail bảng công: còn 2, đã gửi 0, lỗi 0", "badge-soft b-pending",
                "data-mail-user=\"" + a.getId() + "\"", "name=\"issuesOnly\"");

        release.countDown();
        verifySent(A, 1);
        verifySent(B, 1);
        assertThat(statuses().values()).allSatisfy(s -> {
            assertThat(s.getStatus()).isEqualTo(TimesheetMailStatus.Status.SENT);
            assertThat(s.getSentAt()).isNotNull();
            assertThat(s.getRequestedBy()).isEqualTo(HR);
            assertThat(s.getSenderEmail()).isEqualTo(HR);
        });
    }

    @Test
    void haiRequestCungLucChiGuiMoiNguoiMotMail() {
        // Dòng đã có sẵn (lỗi lần trước): khoá unique không chặn được, chỉ synchronized chặn
        for (AppUser u : List.of(a, b)) {
            TimesheetMailStatus old = new TimesheetMailStatus(PERIOD, u.getId());
            old.queue(u.getEmail(), "0".repeat(64), HR, HR);
            old.failed("lỗi cũ");
            statusRepository.save(old);
        }
        blockGraph(new CountDownLatch(1));
        CountDownLatch go = new CountDownLatch(1);
        List<CompletableFuture<String>> presses = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            presses.add(CompletableFuture.supplyAsync(() -> {
                try {
                    go.await(10, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    throw new IllegalStateException(e);
                }
                return send();
            }));
        }
        go.countDown();
        assertThat(presses.stream().map(CompletableFuture::join))
                .filteredOn(m -> m.contains("2 người đang được gửi")).hasSize(1);
        release.countDown();
        verifySent(A, 1);
        verifySent(B, 1);
    }

    @Test
    void mailLoiKhongChanNguoiKhacVaGuiLaiChiGuiNguoiLoi() {
        doThrow(new RuntimeException("x".repeat(900))).when(graphEmailService)
                .sendEmailFrom(anyString(), eq(A), anyString(), anyString());
        send();
        verifySent(A, 1);
        verifySent(B, 1);
        assertThat(statuses().get(a.getId()).getStatus()).isEqualTo(TimesheetMailStatus.Status.FAILED);
        assertThat(statuses().get(a.getId()).getError()).hasSize(500);
        assertThat(statuses().get(b.getId()).getStatus()).isEqualTo(TimesheetMailStatus.Status.SENT);

        doNothing().when(graphEmailService).sendEmailFrom(anyString(), eq(A), anyString(), anyString());
        clearInvocations(graphEmailService);
        assertThat(send()).contains("cho 1 nhân viên", "1 người đã nhận đúng bảng này nên bỏ qua");
        verifySent(A, 1);
        verifySent(B, 0);
        assertThat(statuses().get(a.getId()).getError()).isNull();
    }

    @Test
    void loiNangCuaThuVienKhongLamDungCaDot() {
        doThrow(new StackOverflowError("sdk")).when(graphEmailService)
                .sendEmailFrom(anyString(), anyString(), anyString(), anyString());
        send();
        verifySent(A, 1);
        verifySent(B, 1);
        assertThat(statuses().values()).extracting(TimesheetMailStatus::getStatus)
                .containsOnly(TimesheetMailStatus.Status.FAILED);
    }

    @Test
    void guiRiengMotNguoiKhongPhaiChoDotHangLoat() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        blockGraph(entered);
        send();
        assertThat(entered.await(10, TimeUnit.SECONDS)).isTrue();

        String c = "zqmailts.c@midomax.vn";
        AppUser later = user(c, "Zq Cường", "ZQTS4");
        doNothing().when(graphEmailService).sendEmailFrom(anyString(), eq(c), anyString(), anyString());
        send("employeeCode", "ZQTS4", "userId", later.getId().toString());
        mailDispatcher.awaitTicketMails(); // đợt hàng loạt vẫn đang treo
        assertThat(statuses().get(later.getId()).getStatus()).isEqualTo(TimesheetMailStatus.Status.SENT);
    }

    /** Mất kết nối DB lúc ghi kết quả để lại dòng SENDING không ai giữ: hiện là lỗi và gửi lại được ngay. */
    @Test
    void dongKetKhongChanGuiLai() throws Exception {
        TimesheetMailStatus stuck = new TimesheetMailStatus(PERIOD, a.getId());
        stuck.queue(A, "0".repeat(64), HR, HR);
        stuck.sending();
        statusRepository.save(stuck);

        String json = mockMvc.perform(get("/attendance/timesheet/mail-status?month=11&year=2026")
                .with(login(HR, "ROLE_ADMIN"))).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(json).contains("\"pending\":0", "\"failed\":1", TimesheetMailWorker.LOST_SENDING);
        assertThat(send()).contains("cho 2 nhân viên");
        verifySent(A, 1);
    }

    @Test
    void bangKhongDoiThiBoQuaDoiThiGuiLaiConGuiRiengLuonGui() {
        send();
        mailDispatcher.awaitBulkMails();
        clearInvocations(graphEmailService);

        assertThat(send()).contains("2 người đã nhận đúng bảng này");
        verifySent(A, 0);
        verifySent(B, 0);

        record("ZQTS1", 3, AttendanceRecord.ST_OK, 1.0);
        assertThat(send()).contains("cho 1 nhân viên");
        verifySent(A, 1);
        verifySent(B, 0);

        clearInvocations(graphEmailService);
        assertThat(send("employeeCode", "ZQTS2", "userId", b.getId().toString())).contains("cho 1 nhân viên");
        verifySent(B, 1);
        verifySent(A, 0);
    }

    @Test
    void maTrungGiuaHaiMayThiGuiRiengChiGuiDungNguoi() {
        AppUser twin = user("zqmailts.twin@midomax.vn", "Zq Trùng Mã", "ZQTS1");
        twin.setAttendanceDeviceId(987654L);
        appUserRepository.save(twin);

        send("employeeCode", "ZQTS1", "userId", a.getId().toString());
        verifySent(A, 1);
        verifySent("zqmailts.twin@midomax.vn", 0);
    }

    @Test
    void locCanKiemTraThiChiGuiNguoiCanKiemTra() {
        record("ZQTS2", 4, AttendanceRecord.ST_ABSENT, 0);
        assertThat(send("issuesOnly", "true")).contains("cho 1 nhân viên").doesNotContain("chưa có email");
        verifySent(B, 1);
        verifySent(A, 0);
    }

    @Test
    void khoiDongLaiThiDongDoDangThanhLoi() {
        TimesheetMailStatus queued = new TimesheetMailStatus(PERIOD, a.getId());
        queued.queue(A, "0".repeat(64), HR, HR);
        TimesheetMailStatus sending = new TimesheetMailStatus(PERIOD, b.getId());
        sending.queue(B, "0".repeat(64), HR, HR);
        sending.sending();
        statusRepository.saveAll(List.of(queued, sending));

        worker.failInterrupted();

        assertThat(statuses().get(a.getId()).getError()).isEqualTo(TimesheetMailWorker.LOST_QUEUED);
        assertThat(statuses().get(b.getId()).getError()).isEqualTo(TimesheetMailWorker.LOST_SENDING);
        assertThat(send()).contains("cho 2 nhân viên");
        verifySent(A, 1);
        verifySent(B, 1);
    }

    @Test
    void apiTrangThaiKhongLoEmailVaChanNguoiKhongCoQuyen() throws Exception {
        send();
        mailDispatcher.awaitBulkMails();
        String url = "/attendance/timesheet/mail-status?month=11&year=2026";

        String json = mockMvc.perform(get(url).with(login(HR, "ROLE_ADMIN")))
                .andReturn().getResponse().getContentAsString();
        assertThat(json).contains("\"pending\":0", "\"sent\":2", "\"failed\":0",
                "\"userId\":" + a.getId(), "\"status\":\"SENT\"").doesNotContain("@", "Zq ");

        var denied = mockMvc.perform(get(url).with(login(A, "ROLE_USER"))).andReturn().getResponse();
        assertThat(denied.getRedirectedUrl()).isEqualTo("/");
        assertThat(denied.getContentAsString()).isEmpty();

        assertThat(mockMvc.perform(get("/attendance/timesheet/mail-status?month=13&year=2026")
                .with(login(HR, "ROLE_ADMIN"))).andReturn().getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void xemTruocEscapeMoiGiaTri() throws Exception {
        AppUser evil = user("zqmailts.x'\"<i>@midomax.vn", "');alert(1);//<script>x</script>", "ZQ<b>'");

        String page = mockMvc.perform(get("/attendance/timesheet/preview").with(login(HR, "ROLE_ADMIN"))
                        .param("month", "11").param("year", "2026")
                        .param("employeeCode", "ZQ<b>'").param("userId", evil.getId().toString()))
                .andReturn().getResponse().getContentAsString();
        String outer = page.substring(0, page.indexOf("<iframe"));
        assertThat(outer).doesNotContain("<script>", "<i>", "ZQ<b>", "');alert")
                .contains("this.dataset.name", "&#39;);alert(1);//&lt;script&gt;");

        var missing = mockMvc.perform(get("/attendance/timesheet/preview").with(login(HR, "ROLE_ADMIN"))
                        .param("month", "11").param("year", "2026").param("employeeCode", "<script>x</script>"))
                .andReturn().getResponse();
        assertThat(missing.getStatus()).isEqualTo(404);
        assertThat(missing.getContentAsString()).doesNotContain("<script>").contains("&lt;script&gt;");
    }
}

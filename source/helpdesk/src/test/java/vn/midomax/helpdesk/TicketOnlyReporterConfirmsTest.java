package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Xác nhận hoàn thành ticket là việc của NGƯỜI GỬI: IT phụ trách / Admin không xác nhận hay đóng thay.
 * Người gửi không phản hồi thì TicketAutoCloseScheduler tự đóng sau 3 ngày.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TicketOnlyReporterConfirmsTest {

    private static final String REPORTER = "zqnguoigui.tk@midomax.vn";
    private static final String IT = "zqit.tk@midomax.vn";

    @Autowired private MockMvc mockMvc;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private TicketAutoCloseScheduler autoCloseScheduler;
    @Autowired private AppUserRepository appUserRepository;
    @org.springframework.test.context.bean.override.mockito.MockitoBean private GraphEmailService graphEmailService; // không gửi mail thật

    private DefaultOidcUser user(String email, String role, String... groups) {
        OidcIdToken token = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", email, "name", "Ten " + email, "email", email));
        List<SimpleGrantedAuthority> auth = new ArrayList<>(List.of(new SimpleGrantedAuthority(role)));
        for (String g : groups) auth.add(new SimpleGrantedAuthority("GROUP_" + g));
        return new DefaultOidcUser(auth, token, "name");
    }

    private Ticket resolvedTicket(LocalDateTime itDoneAt) {
        Ticket t = new Ticket();
        t.setTitle("Mất mạng phòng kho");
        t.setCategory(ItGroup.SOFTWARE.name());
        t.setPriority("LOW");
        t.setStatus("RESOLVED");
        t.setReporterName(REPORTER);
        t.setAssignee(IT);
        t.setCreatedAt(itDoneAt.minusHours(2));
        t.setSlaDeadline(itDoneAt.plusDays(1));
        t.setItCompletedAt(itDoneAt);
        t.setCompletedAt(itDoneAt);
        return ticketRepository.save(t);
    }

    private String statusOf(Long id) {
        return ticketRepository.findById(id).orElseThrow().getStatus();
    }

    @Test
    void itPhuTrachVaAdminKhongXacNhanThayDuoc() throws Exception {
        Ticket t = resolvedTicket(LocalDateTime.now().minusHours(1));
        for (DefaultOidcUser who : List.of(user(IT, "ROLE_IT", "SOFTWARE"), user("zqadmin.tk@midomax.vn", "ROLE_ADMIN"))) {
            mockMvc.perform(post("/ticket/user-confirm-resolve").param("id", t.getId().toString())
                            .with(oidcLogin().oidcUser(who)).with(csrf()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/ticket/user-report-issue").param("id", t.getId().toString()).param("userFeedback", "x")
                            .with(oidcLogin().oidcUser(who)).with(csrf()))
                    .andExpect(status().isForbidden());
        }
        assertThat(statusOf(t.getId())).isEqualTo("RESOLVED");
    }

    @Test
    void itKhongTuChonClosedODFormSua() throws Exception {
        Ticket t = resolvedTicket(LocalDateTime.now().minusHours(1));
        mockMvc.perform(post("/ticket/update").param("id", t.getId().toString()).param("status", "closed")
                        .with(oidcLogin().oidcUser(user(IT, "ROLE_IT", "SOFTWARE"))).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/ticket/update-inline").param("id", t.getId().toString()).param("status", "closed")
                        .with(oidcLogin().oidcUser(user("zqadmin.tk@midomax.vn", "ROLE_ADMIN"))).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(statusOf(t.getId())).isEqualTo("RESOLVED");
    }

    @Test
    void chiNguoiGuiXacNhanDuocVaChiNguoiGuiThayNut() throws Exception {
        Ticket t = resolvedTicket(LocalDateTime.now().minusHours(1));
        mockMvc.perform(get("/ticket/detail/" + t.getId()).with(oidcLogin().oidcUser(user(IT, "ROLE_IT", "SOFTWARE"))))
                .andExpect(jsonPath("$.viewerIsReporter").value(false))
                .andExpect(jsonPath("$.autoCloseAtStr").isNotEmpty());
        mockMvc.perform(get("/ticket/detail/" + t.getId()).with(oidcLogin().oidcUser(user(REPORTER, "ROLE_USER"))))
                .andExpect(jsonPath("$.viewerIsReporter").value(true));

        mockMvc.perform(post("/ticket/user-confirm-resolve").param("id", t.getId().toString())
                        .with(oidcLogin().oidcUser(user(REPORTER, "ROLE_USER"))).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(statusOf(t.getId())).isEqualTo("CLOSED");
    }

    /** IT tạo ticket (hộ người dùng) rồi tự nhận: vừa là người gửi vừa là người xử lý → vẫn không tự xác nhận được. */
    @Test
    void nguoiNhanXuLyKhongTuXacNhanKeCaKhiLaNguoiGui() throws Exception {
        Ticket t = resolvedTicket(LocalDateTime.now().minusDays(3).minusHours(1));
        t.setReporterName(IT);
        t.setAssignee(IT.toUpperCase()); // so không phân biệt hoa thường
        ticketRepository.save(t);
        DefaultOidcUser it = user(IT, "ROLE_IT", "SOFTWARE");

        mockMvc.perform(get("/ticket/detail/" + t.getId()).with(oidcLogin().oidcUser(it)))
                .andExpect(jsonPath("$.viewerIsReporter").value(true))
                .andExpect(jsonPath("$.viewerIsHandler").value(true));
        mockMvc.perform(post("/ticket/user-confirm-resolve").param("id", t.getId().toString())
                        .with(oidcLogin().oidcUser(it)).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(statusOf(t.getId())).isEqualTo("RESOLVED");

        // Người gửi KHÔNG phải người xử lý thì không bị ảnh hưởng
        mockMvc.perform(get("/ticket/detail/" + resolvedTicket(LocalDateTime.now()).getId()).with(oidcLogin().oidcUser(user(REPORTER, "ROLE_USER"))))
                .andExpect(jsonPath("$.viewerIsReporter").value(true))
                .andExpect(jsonPath("$.viewerIsHandler").value(false));

        // Không ai xác nhận được → vẫn tự đóng sau 3 ngày
        autoCloseScheduler.autoCloseUnconfirmedTickets();
        assertThat(statusOf(t.getId())).isEqualTo("CLOSED");
    }

    /** Lách luật: không đứng tên xử lý (chưa gán / gỡ gán) rồi tự báo xong và tự xác nhận → vẫn bị chặn nhờ resolvedBy. */
    @Test
    void nguoiBaoHoanThanhKhongTuXacNhanDuChuaGanHoacGoGan() throws Exception {
        Ticket t = resolvedTicket(LocalDateTime.now().minusDays(4)); // từng báo xong 4 ngày trước rồi mở lại
        t.setStatus("PROGRESS");
        t.setReporterName(IT);
        t.setAssignee(null);
        ticketRepository.save(t);
        DefaultOidcUser it = user(IT, "ROLE_IT", "SOFTWARE");
        String id = t.getId().toString();

        mockMvc.perform(post("/ticket/update-inline").param("id", id).param("status", "resolved")
                        .with(oidcLogin().oidcUser(it)).with(csrf()))
                .andExpect(status().isOk());
        Ticket saved = ticketRepository.findById(t.getId()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo("RESOLVED");
        assertThat(saved.getResolvedBy()).isEqualToIgnoringCase(IT);
        // Báo xong lần nữa phải tính lại mốc 3 ngày — không dùng mốc cũ rồi tự đóng ngay
        assertThat(saved.getItCompletedAt()).isAfter(LocalDateTime.now().minusMinutes(5));
        autoCloseScheduler.autoCloseUnconfirmedTickets();
        assertThat(statusOf(t.getId())).isEqualTo("RESOLVED");

        mockMvc.perform(get("/ticket/detail/" + id).with(oidcLogin().oidcUser(it)))
                .andExpect(jsonPath("$.viewerIsReporter").value(true))
                .andExpect(jsonPath("$.viewerIsHandler").value(true));
        mockMvc.perform(post("/ticket/user-confirm-resolve").param("id", id).with(oidcLogin().oidcUser(it)).with(csrf()))
                .andExpect(status().isForbidden());

        // Tự gán rồi gỡ gán cũng không lách được
        for (String assignee : List.of(IT, "")) {
            mockMvc.perform(post("/ticket/assign").param("id", id).param("assignee", assignee)
                            .with(oidcLogin().oidcUser(it)).with(csrf()))
                    .andExpect(status().isOk());
        }
        assertThat(ticketRepository.findById(t.getId()).orElseThrow().getAssignee()).isNull();
        mockMvc.perform(post("/ticket/user-confirm-resolve").param("id", id).with(oidcLogin().oidcUser(it)).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(statusOf(t.getId())).isEqualTo("RESOLVED");
    }

    @Test
    void lyDoDongGhiHoTenNguoiGuiKhongPhaiEmail() throws Exception {
        appUserRepository.save(new AppUser(REPORTER, "Nguyễn Thành Tín", "USER"));
        Ticket t = resolvedTicket(LocalDateTime.now().minusHours(1));
        mockMvc.perform(post("/ticket/user-confirm-resolve").param("id", t.getId().toString())
                        .with(oidcLogin().oidcUser(user(REPORTER, "ROLE_USER"))).with(csrf()))
                .andExpect(status().is3xxRedirection());
        assertThat(ticketRepository.findById(t.getId()).orElseThrow().getCloseReason())
                .isEqualTo("Người dùng (Nguyễn Thành Tín) xác nhận đã xử lý xong (hết lỗi)");

        // Ticket cũ đã lưu email trong lý do đóng → hiển thị ra họ tên
        Ticket old = resolvedTicket(LocalDateTime.now().minusDays(1));
        old.setStatus("CLOSED");
        old.setCloseReason("Người dùng (" + REPORTER.toUpperCase() + ") xác nhận đã xử lý xong (hết lỗi)");
        ticketRepository.save(old);
        mockMvc.perform(get("/ticket/detail/" + old.getId()).with(oidcLogin().oidcUser(user(IT, "ROLE_IT", "SOFTWARE"))))
                .andExpect(jsonPath("$.closeReasonDisplay").value("Người dùng (Nguyễn Thành Tín) xác nhận đã xử lý xong (hết lỗi)"));
    }

    @Test
    void quaBaNgayNguoiGuiKhongPhanHoiThiTuDong() {
        Ticket old = resolvedTicket(LocalDateTime.now().minusDays(3).minusHours(1));
        Ticket fresh = resolvedTicket(LocalDateTime.now().minusDays(2));
        autoCloseScheduler.autoCloseUnconfirmedTickets();
        assertThat(statusOf(old.getId())).isEqualTo("CLOSED");
        assertThat(ticketRepository.findById(old.getId()).orElseThrow().getCloseReason()).contains("3 ngày");
        assertThat(statusOf(fresh.getId())).isEqualTo("RESOLVED");
    }
}

package vn.midomax.helpdesk;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Nền chung cho test ticket đi qua HTTP. CỐ Ý không đặt @Transactional: mỗi request phải có phiên Hibernate
 * riêng (open-in-view) như khi chạy thật, và đọc lại DB phải thấy đúng dữ liệu đã ghi chứ không phải đối
 * tượng còn trong bộ nhớ. Đổi lại phải tự xoá dữ liệu đã tạo.
 */
@SpringBootTest
@AutoConfigureMockMvc
abstract class TicketHttpTestSupport {

    static final String REPORTER = "zqgiao.nguoigui@midomax.vn";
    static final String ADMIN = "zqgiao.admin@midomax.vn";
    static final String IT_A = "zqgiao.ita@midomax.vn";
    static final String IT_B = "zqgiao.itb@midomax.vn";
    static final String TOKEN = "zqgiaoticket";

    @Autowired MockMvc mockMvc;
    @Autowired TicketRepository ticketRepository;
    @Autowired TicketService ticketService;
    @Autowired AppUserRepository appUserRepository;
    @Autowired NotificationRepository notificationRepository;
    @Autowired MailDispatcher mailDispatcher;
    @MockitoBean GraphEmailService graphEmailService; // chỉ chặn mail thật, còn lại chạy thật

    private final List<Long> ticketIds = new ArrayList<>();
    private final List<Long> userIds = new ArrayList<>();

    @AfterEach
    void donDuLieu() {
        mailDispatcher.awaitTicketMails(); // mail còn trong hàng không được lọt sang test sau
        ticketRepository.deleteAllById(ticketIds);
        appUserRepository.deleteAllById(userIds);
        notificationRepository.deleteAll(notificationRepository.findByRecipientInAndReadStatusFalse(
                List.of(REPORTER, ADMIN, IT_A, IT_B)));
        ticketService.invalidateItStaffCache();
    }

    AppUser saveUser(String email, String fullName, String role, String department, ItGroup... groups) {
        AppUser u = new AppUser(email, fullName, role);
        u.setDepartment(department);
        u.setItGroups(groups.length == 0 ? EnumSet.noneOf(ItGroup.class) : EnumSet.of(groups[0], groups));
        u = appUserRepository.save(u);
        userIds.add(u.getId());
        ticketService.invalidateItStaffCache();
        return u;
    }

    Ticket saveTicket(String status, String assignee) {
        Ticket t = new Ticket();
        t.setTitle(TOKEN + " máy in kẹt giấy");
        t.setCategory(ItGroup.SOFTWARE.name());
        t.setPriority("LOW");
        t.setStatus(status);
        t.setReporterName(REPORTER);
        t.setReporterDepartment("Kế toán");
        t.setAssignee(assignee);
        t.setCreatedAt(LocalDateTime.now().minusHours(2));
        t.setSlaDeadline(LocalDateTime.now().plusDays(1));
        t = ticketRepository.save(t);
        ticketIds.add(t.getId());
        return t;
    }

    Ticket reload(Ticket t) {
        return ticketRepository.findById(t.getId()).orElseThrow();
    }

    static DefaultOidcUser login(String email, String role, String... groups) {
        OidcIdToken token = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", email, "name", "Ten " + email, "email", email));
        List<SimpleGrantedAuthority> auth = new ArrayList<>(List.of(new SimpleGrantedAuthority(role)));
        for (String g : groups) auth.add(new SimpleGrantedAuthority("GROUP_" + g));
        return new DefaultOidcUser(auth, token, "name");
    }

    /** POST với tham số dạng "tên", "giá trị", "tên", "giá trị"... */
    ResultActions postAs(DefaultOidcUser who, String url, Ticket t, String... params) throws Exception {
        var request = post(url).param("id", t.getId().toString()).with(oidcLogin().oidcUser(who)).with(csrf());
        for (int i = 0; i < params.length; i += 2) request.param(params[i], params[i + 1]);
        return mockMvc.perform(request);
    }

    long bells(String recipient, String type) {
        return notificationRepository.findTop20ByRecipientInOrderByCreatedAtDesc(List.of(recipient)).stream()
                .filter(n -> type.equals(n.getType())).count();
    }

    void verifyMails(String to, int count) {
        mailDispatcher.awaitTicketMails(); // mail gửi ở nền: chờ gửi xong rồi mới đếm
        verify(graphEmailService, times(count)).sendEmail(argThat(to::equalsIgnoreCase), anyString(), anyString());
    }
}

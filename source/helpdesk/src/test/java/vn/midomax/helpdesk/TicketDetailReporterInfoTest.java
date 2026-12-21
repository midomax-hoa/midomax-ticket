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
import java.util.List;
import java.util.Map;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Hộp "Chi tiết Ticket" phải có thông tin người gửi: họ tên (tra từ tài khoản), phòng ban, email, lúc gửi. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TicketDetailReporterInfoTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private TicketRepository ticketRepository;
    @Autowired private AppUserRepository appUserRepository;

    @Test
    void chiTietTicketTraVeHoTenPhongBanVaLucGui() throws Exception {
        appUserRepository.save(new AppUser("zqnguoigui@midomax.vn", "Lê Thị Người Gửi", "USER"));
        Ticket t = new Ticket();
        t.setTitle("Máy in không in được");
        t.setCategory(ItGroup.SOFTWARE.name());
        t.setPriority("LOW");
        t.setStatus("OPEN");
        t.setReporterName("zqnguoigui@midomax.vn");
        t.setReporterDepartment("Kế toán");
        t.setCreatedAt(LocalDateTime.of(2026, 12, 21, 9, 5));
        t.setSlaDeadline(LocalDateTime.of(2026, 12, 22, 9, 5));
        t = ticketRepository.save(t);

        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub", "name", "Admin Kiem Thu", "email", "zqadmin@midomax.vn"));
        DefaultOidcUser admin = new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), token, "name");

        mockMvc.perform(get("/ticket/detail/" + t.getId()).with(oidcLogin().oidcUser(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reporterDisplayName").value("Lê Thị Người Gửi"))
                .andExpect(jsonPath("$.reporterName").value("zqnguoigui@midomax.vn"))
                .andExpect(jsonPath("$.reporterDepartment").value("Kế toán"))
                .andExpect(jsonPath("$.createdAtStr").value("09:05 21/12/2026"));
    }
}

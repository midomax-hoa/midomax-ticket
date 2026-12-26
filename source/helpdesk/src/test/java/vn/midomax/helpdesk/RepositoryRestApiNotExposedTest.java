package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Không được tự động mở API CRUD cho repository (Spring Data REST): lộ mật khẩu băm, tự đổi quyền. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RepositoryRestApiNotExposedTest {

    private static final String EMAIL = "zqrest.user@midomax.vn";

    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private TicketRepository ticketRepository;

    private RequestPostProcessor normalUser() {
        OidcIdToken token = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", EMAIL, "name", "Zq Rest User", "email", EMAIL));
        return oidcLogin().oidcUser(new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("ROLE_USER")), token, "name"));
    }

    @Test
    void repositoryEndpointsDoNotExist() throws Exception {
        for (String path : new String[]{"/appUsers", "/tickets", "/workReports", "/leaveRequests",
                "/attendanceLogs", "/invoiceEntries", "/profile/appUsers"}) {
            mockMvc.perform(get(path).with(normalUser()))
                    .andExpect(status().isNotFound());
        }
    }

    @Test
    void userCannotChangeOwnRole() throws Exception {
        AppUser u = appUserRepository.saveAndFlush(new AppUser(EMAIL, "Zq Rest User", "ROLE_USER"));

        mockMvc.perform(patch("/appUsers/{id}", u.getId()).with(normalUser())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ROLE_ADMIN\"}"))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(404, 405));

        assertThat(appUserRepository.findById(u.getId()).orElseThrow().getRole()).isEqualTo("ROLE_USER");
    }

    @Test
    void userCannotDeleteTicket() throws Exception {
        Ticket t = new Ticket();
        t.setTitle("Zq ticket không được xoá");
        t.setCategory(ItGroup.SOFTWARE.name());
        t.setPriority("LOW");
        t.setStatus("OPEN");
        t.setReporterName(EMAIL);
        t.setCreatedAt(LocalDateTime.now());
        t = ticketRepository.saveAndFlush(t);

        mockMvc.perform(delete("/tickets/{id}", t.getId()).with(normalUser()))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(404, 405));

        assertThat(ticketRepository.findById(t.getId())).isPresent();
    }
}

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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Trưởng phòng chỉ xử lý đơn phòng mình; không ai tự duyệt đơn của chính mình. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LeaveRequestApprovalScopeTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private LeaveRequestRepository leaveRequestRepository;

    private AppUser head(String email, String dept, String code) {
        AppUser u = new AppUser(email, "TP " + dept, "ROLE_USER");
        u.setDepartment(dept);
        u.setDeptHead(true);
        u.setEmployeeCode(code);
        return appUserRepository.save(u);
    }

    private DefaultOidcUser login(String email) {
        OidcIdToken t = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "s-" + email, "name", email, "email", email));
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), t, "name");
    }

    private LeaveRequest pending(String dept, String code) {
        LeaveRequest r = new LeaveRequest();
        r.setType(LeaveRequest.TYPE_LEAVE);
        r.setStatus(LeaveRequest.ST_PENDING);
        r.setDepartment(dept);
        r.setEmployeeCode(code);
        r.setRequesterName("zq" + code);
        r.setRequestDate(LocalDate.now().plusDays(5));
        return leaveRequestRepository.save(r);
    }

    private String statusOf(LeaveRequest r) {
        return leaveRequestRepository.findById(r.getId()).orElseThrow().getStatus();
    }

    @Test
    void headCannotViewOrRejectOtherDepartmentRequest() throws Exception {
        head("zq.head.itd@midomax.vn", "ZQITD", "8801");
        LeaveRequest other = pending("ZQMKT", "8802");

        mockMvc.perform(get("/attendance/requests/" + other.getId() + "/view")
                        .with(oidcLogin().oidcUser(login("zq.head.itd@midomax.vn"))))
                .andExpect(redirectedUrl("/attendance/my"));
        mockMvc.perform(get("/attendance/requests/" + other.getId() + "/file")
                        .with(oidcLogin().oidcUser(login("zq.head.itd@midomax.vn"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/attendance/requests/" + other.getId() + "/reject")
                        .with(oidcLogin().oidcUser(login("zq.head.itd@midomax.vn"))));
        assertThat(statusOf(other)).isEqualTo(LeaveRequest.ST_PENDING);
    }

    @Test
    void headCannotApproveOwnRequestButCanApproveTeammate() throws Exception {
        head("zq.head.b2b@midomax.vn", "ZQB2B", "8803");
        LeaveRequest own = pending("ZQB2B", "8803");
        LeaveRequest teammate = pending("ZQB2B", "8804");

        mockMvc.perform(post("/attendance/requests/" + own.getId() + "/approve")
                .with(oidcLogin().oidcUser(login("zq.head.b2b@midomax.vn"))));
        assertThat(statusOf(own)).isEqualTo(LeaveRequest.ST_PENDING);

        mockMvc.perform(post("/attendance/requests/" + teammate.getId() + "/approve")
                .with(oidcLogin().oidcUser(login("zq.head.b2b@midomax.vn"))));
        assertThat(statusOf(teammate)).isEqualTo(LeaveRequest.ST_HEAD_APPROVED);
    }
}

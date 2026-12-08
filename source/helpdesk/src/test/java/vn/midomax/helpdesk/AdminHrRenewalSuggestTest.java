package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * API gợi ý tìm (nhóm B): user (chỉ ADMIN), gia hạn (cần phân hệ Mạng/CCDC), nhân viên (HR),
 * đơn từ (trưởng phòng chỉ thấy phòng mình). Dùng từ khoá "zqx" để không đụng dữ liệu thật.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminHrRenewalSuggestTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private SoftwareLicenseRepository licenseRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private LeaveRequestRepository leaveRequestRepository;

    private MockHttpServletRequestBuilder as(String email, String role, MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + email, "name", "Zqx Login", "email", email));
        return req.with(oidcLogin().oidcUser(
                new DefaultOidcUser(List.of(new SimpleGrantedAuthority(role)), token, "name")));
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder req) {
        return as("zqx.admin@midomax.vn", "ROLE_ADMIN", req);
    }

    private AppUser user(String email, String fullName, String role) {
        return appUserRepository.save(new AppUser(email, fullName, role));
    }

    // ---------- User (ADMIN only) ----------

    @Test
    void userSuggestIsAdminOnlyAndFoldsVietnameseDiacritics() throws Exception {
        AppUser u = user("zqx.van@midomax.vn", "Nguyễn Zqxvan", "ROLE_USER");

        mockMvc.perform(asAdmin(get("/api/admin/users/suggest").param("q", "nguyen zqxvan")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(u.getId()))
                .andExpect(jsonPath("$.items[0].badge").value("User"))
                .andExpect(jsonPath("$.items[0].password").doesNotExist())
                .andExpect(jsonPath("$.more").value(false));

        mockMvc.perform(as("zqx.user@midomax.vn", "ROLE_USER", get("/api/admin/users/suggest").param("q", "zqx")))
                .andExpect(status().isForbidden());
        mockMvc.perform(as("zqx.it@midomax.vn", "ROLE_IT", get("/api/admin/users/suggest").param("q", "zqx")))
                .andExpect(status().isForbidden());
    }

    @Test
    void userSuggestReturnsAtMostTenAndFlagsMore() throws Exception {
        for (int i = 1; i <= 12; i++) {
            user("zqxmany" + i + "@midomax.vn", "Zqxmany " + i, "ROLE_USER");
        }
        mockMvc.perform(asAdmin(get("/api/admin/users/suggest").param("q", "zqxmany")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(10))
                .andExpect(jsonPath("$.more").value(true));
    }

    @Test
    void userSuggestBlankQueryIsEmpty() throws Exception {
        mockMvc.perform(asAdmin(get("/api/admin/users/suggest").param("q", "   ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.more").value(false));
    }

    // ---------- Gia hạn (cần phân hệ Mạng hoặc Công cụ dụng cụ) ----------

    @Test
    void renewalSuggestDeniedWithoutNetworkOrAssetsAccess() throws Exception {
        mockMvc.perform(as("zqx.nomodule@midomax.vn", "ROLE_USER",
                        get("/renewals/api/suggest").param("q", "zqx")))
                .andExpect(status().isForbidden());
    }

    @Test
    void renewalSuggestFindsByNameOrVendorAndLinksToHistory() throws Exception {
        SoftwareLicense l = new SoftwareLicense();
        l.setName("Zqx License Pro");
        l.setVendor("Zqx Vendor");
        l.setExpiryDate(LocalDate.now().plusDays(200));
        l = licenseRepository.save(l);

        mockMvc.perform(asAdmin(get("/renewals/api/suggest").param("q", "zqx vendor")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].title").value("Zqx License Pro"))
                .andExpect(jsonPath("$.items[0].url").value("/renewals/" + l.getId() + "/history"))
                .andExpect(jsonPath("$.items[0].badge").value("Bình thường"));
    }

    // ---------- Nhân viên (phân hệ HR) ----------

    @Test
    void employeeSuggestUsesDeepLinkAndIsHrProtected() throws Exception {
        Employee e = new Employee();
        e.setEmployeeCode("ZQX01");
        e.setFullName("Zqx Nhân Sự");
        e.setDepartment("ITD");
        e = employeeRepository.save(e);

        mockMvc.perform(asAdmin(get("/employees/api/suggest").param("q", "zqx01")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].url").value("/employees?id=" + e.getId() + "&action=view"));
        // Không dấu vẫn khớp tên có dấu
        mockMvc.perform(asAdmin(get("/employees/api/suggest").param("q", "zqx nhan su")))
                .andExpect(jsonPath("$.items.length()").value(1));

        // Không có phân hệ HR → interceptor chuyển về trang chủ, không lộ dữ liệu
        mockMvc.perform(as("zqx.nohr@midomax.vn", "ROLE_USER", get("/employees/api/suggest").param("q", "zqx")))
                .andExpect(status().is3xxRedirection());
    }

    // ---------- Đơn từ: trưởng phòng chỉ thấy phòng mình ----------

    private void request(String code, String fullName, String dept) {
        LeaveRequest r = new LeaveRequest();
        r.setEmployeeCode(code);
        r.setRequesterName(fullName);
        r.setRequesterFullName(fullName);
        r.setDepartment(dept);
        r.setType(LeaveRequest.TYPE_LEAVE);
        r.setRequestDate(LocalDate.now());
        leaveRequestRepository.save(r);
    }

    @Test
    void requestSuggestRespectsDeptHeadScopeAndHrSeesAll() throws Exception {
        AppUser head = user("zqx.head@midomax.vn", "Zqx Truong Phong", "ROLE_USER");
        head.setDepartment("B2B");
        head.setDeptHead(true);
        appUserRepository.save(head);
        user("zqx.hr@midomax.vn", "Zqx Nhan Su", "ROLE_ADMIN");
        user("zqx.plain@midomax.vn", "Zqx Thuong", "ROLE_USER");
        request("9801", "Zqx Nhanvien B2B", "B2B");
        request("9802", "Zqx Nhanvien ITD", "ITD");

        // Trưởng phòng B2B: chỉ đơn phòng B2B
        mockMvc.perform(as("zqx.head@midomax.vn", "ROLE_USER",
                        get("/attendance/requests/api/suggest").param("q", "zqx nhanvien")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].title").value("Zqx Nhanvien B2B — Nghỉ phép"));

        // Nhân sự (Admin): thấy cả hai phòng, link xem phiếu đúng định dạng
        String body = mockMvc.perform(as("zqx.hr@midomax.vn", "ROLE_ADMIN",
                        get("/attendance/requests/api/suggest").param("q", "zqx nhanvien")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        assertThat(body).contains("/attendance/requests/").contains("/view");

        // Nhân viên thường: không có quyền duyệt → 403
        mockMvc.perform(as("zqx.plain@midomax.vn", "ROLE_USER",
                        get("/attendance/requests/api/suggest").param("q", "zqx")))
                .andExpect(status().isForbidden());
    }
}

package vn.midomax.helpdesk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import vn.midomax.helpdesk.tet.TetTheme;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Bật giao diện Tết (giả lập ngày 20/01/2027): trang nạp CSS Tết và vẫn render trọn vẹn. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
        "app.tet-theme.enabled=true",
        "app.tet-theme.start=2026-12-29",
        "app.tet-theme.return-date=2027-03-15",
        "app.tet-theme.today=2027-01-20"})
class TetThemePagesTest {

    private static final String EMAIL = "tet.kiemthu@midomax.vn";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private TetTheme tetTheme;

    /** Lịch công cá nhân cần tài khoản có mã chấm công (rollback sau mỗi test). */
    @BeforeEach
    void taoNguoiCoMaChamCong() {
        AppUser user = new AppUser(EMAIL, "Nguoi Kiem Thu", "ROLE_ADMIN");
        user.setEmployeeCode("TET2027");
        appUserRepository.save(user);
    }

    private String load(String path) throws Exception {
        OidcIdToken idToken = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "s", "name", "Nguoi Kiem Thu", "email", EMAIL));
        DefaultOidcUser user = new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), idToken, "name");
        return mockMvc.perform(get(path).with(oidcLogin().oidcUser(user)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void trangDangNhapCoCssTet() throws Exception {
        String html = mockMvc.perform(get("/login")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("/css/tet-2027/tet-dang-nhap.css?v=6", "/css/tet-2027/tet-trong-dong-xoay.css?v=7", "/js/tet-2027/tet-dan-chim-bay.js?v=5", "family=Be+Vietnam+Pro", "Phudu",
                "data-tet=\"on\"", "class=\"tet-chim\"", "Đăng nhập", "</html>");
    }

    @ParameterizedTest
    @ValueSource(strings = {"/admin-home", "/user-home", "/dashboard", "/ticket-management",
            "/attendance/checkin", "/attendance/my?month=2&year=2027"})
    void trangTrongCoCssTetVaKhongConMuNoel(String path) throws Exception {
        String html = load(path);

        assertThat(html).contains("/css/tet-2027/tet-bien-mau-va-nen.css?v=1", "/css/tet-2027/tet-sidebar.css?v=11", "/css/tet-2027/tet-trong-dong-xoay.css?v=7", "/js/tet-2027/tet-dan-chim-bay.js?v=5",
                "/css/tet-2027/tet-dai-chuc-trang-trong.css?v=1", "/css/tet-2027/tet-bang-nut-popup.css?v=3",
                "/images/tet-2027/logo-kamito-nhu-vang.svg?v=1", "class=\"tet-sidebar-foot\"", "class=\"tet-chim\"",
                "class=\"tet-canh-mai\"", "--tet-so:\"16 ngày\"");
        assertThat(html).doesNotContain("class=\"xmas-hat\"", "class=\"xmas-snow\"");
        // dashboard.html không có thẻ đóng html, lấy script cuối trang làm mốc
        assertThat(html).as("lỗi giữa trang vẫn trả 200 nên phải kiểm cuối trang")
                .containsAnyOf("</html>", "Lỗi khi tải danh sách lịch làm việc IT");
    }

    @Test
    void trangChuDungBannerTet() throws Exception {
        assertThat(load("/admin-home")).contains("class=\"tet-banner\"", "<i class=\"dao\"></i><i class=\"tuyet-mai\"></i><i class=\"mai\"></i>",
                "/js/tet-2027/tet-doi-hoa-banner.js?v=2").doesNotContain("class=\"ks-hero\"");
    }

    /** Nhánh năm mới và nhánh sau Rằm chỉ chạy đúng dịp nghỉ, nên phải render thử trước. */
    @ParameterizedTest
    @CsvSource({"2027-02-06,Mùng 1 tháng Giêng,true", "2027-02-20,Rằm tháng Giêng,true", "2027-02-21,16 tháng Giêng,false"})
    void trangVanDuKhiSangNamMoi(String today, String lunar, boolean lucky) throws Exception {
        Object giuLai = ReflectionTestUtils.getField(tetTheme, "fixedToday");
        ReflectionTestUtils.setField(tetTheme, "fixedToday", LocalDate.parse(today));
        try {
            assertThat(mockMvc.perform(get("/login")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                    .contains(lunar, "</html>").doesNotContain("Giao thừa</span>");
            for (String home : new String[]{"/admin-home", "/user-home"}) {
                String html = load(home);
                assertThat(html).contains("Xuân Đinh Mùi</b>", lunar, "id=\"createTicketModal\"", "</html>")
                        .doesNotContain("id=\"tetDemNguoc\"");
                assertThat(html.contains("id=\"tet-mau-nut-loc\"")).isEqualTo(lucky);
            }
        } finally {
            ReflectionTestUtils.setField(tetTheme, "fixedToday", giuLai);
        }
    }

    @Test
    void trangChamCongNhacLichNghi() throws Exception {
        assertThat(load("/attendance/checkin"))
                .contains("class=\"tet-lich-nghi\"", "04/02 (28 Tết) đến hết 10/02 (Mùng 5)", "id=\"gpsCamWrap\"");
    }

    @Test
    void lichCongDanhDauBayNgayNghi() throws Exception {
        String html = load("/attendance/my?month=2&year=2027");

        assertThat(html.split("class=\"tet-nhan-nghi\"", -1)).hasSize(7 + 1);
        assertThat(html.split(" tet-ngay-nghi\"", -1)).hasSize(7 + 1);
        assertThat(html).contains("28 Tết<small>Nghỉ Tết</small>", "Mùng 5<small>Nghỉ Tết</small>");
    }
}

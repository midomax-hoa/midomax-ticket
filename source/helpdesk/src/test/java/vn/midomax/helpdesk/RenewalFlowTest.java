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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Trang Gia hạn & Hợp đồng: render template, CRUD, và luồng "Đã gia hạn".
 *
 * Điểm mong manh nhất là TEMPLATE: lỗi biểu thức Thymeleaf không hề xuất hiện lúc
 * biên dịch, chỉ nổ khi render — nên phải có test gọi thật vào trang.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RenewalFlowTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private SoftwareLicenseRepository repo;
    @Autowired private RenewalHistoryRepository historyRepo;

    private DefaultOidcUser principal(String role, String email) {
        OidcIdToken idToken = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "s", "name", email, "email", email));
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority(role)), idToken, "name");
    }

    private DefaultOidcUser admin() {
        return principal("ROLE_ADMIN", "kiemthu@midomax.vn");
    }

    /** Khoản mẫu; ngày hết hạn tính từ hôm nay để test không mục theo thời gian. */
    private SoftwareLicense given(String name, RenewalType type, RenewalCycle cycle,
                                  LocalDate expiry, long cost, String owner) {
        SoftwareLicense r = new SoftwareLicense();
        r.setName(name);
        r.setType(type.name());
        r.setRenewCycle(cycle.name());
        r.setExpiryDate(expiry);
        r.setCostAmount(cost);
        r.setOwnerUsername(owner);
        r.setActive(Boolean.TRUE);
        r.setAlertDays(30);
        return repo.save(r);
    }

    @Test
    void trangRenewalsRenderDuocVaHienKhoanVuaTao() throws Exception {
        given("Internet FTTH test", RenewalType.MANG, RenewalCycle.YEARLY,
                LocalDate.now().plusDays(10), 12_500_000L, "kiemthu@midomax.vn");

        String html = mockMvc.perform(get("/renewals").with(oidcLogin().oidcUser(admin())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("Internet FTTH test");
        assertThat(html).as("nhãn loại phải ra tiếng Việt").contains("Gói cước mạng");
        assertThat(html).as("badge sắp hết hạn").contains("Sắp hết hạn");
        assertThat(html).as("ô thống kê chi phí phải render").contains("CHI / THÁNG");
        assertThat(html).as("bảng phải có data-label để chuyển thành thẻ trên điện thoại")
                .contains("data-label=\"Hết hạn\"");
    }

    /** Mỗi tab loại là một lần render riêng — lọc theo type phải render được hết. */
    @Test
    void moiTabLoaiRenderDuoc() throws Exception {
        for (RenewalType t : RenewalType.values()) {
            mockMvc.perform(get("/renewals").param("type", t.name())
                            .with(oidcLogin().oidcUser(admin())))
                    .andExpect(status().isOk());
        }
    }

    /** Cột số ghế chỉ hiện ở tab phần mềm; số cột đổi nên đây là chỗ dễ vỡ bảng. */
    @Test
    void tabPhanMemHienCotSoGhe() throws Exception {
        String html = mockMvc.perform(get("/renewals").param("type", "PHAN_MEM")
                        .with(oidcLogin().oidcUser(admin())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("Đã mua");

        String htmlMang = mockMvc.perform(get("/renewals").param("type", "MANG")
                        .with(oidcLogin().oidcUser(admin())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(htmlMang).as("tab gói cước mạng không được hiện cột số ghế").doesNotContain(">Đã mua<");
    }

    @Test
    void taoKhoanQuaFormRoiSuaDuoc() throws Exception {
        mockMvc.perform(post("/renewals/save").with(oidcLogin().oidcUser(admin()))
                        .param("name", "midomax.vn test")
                        .param("type", "DOMAIN_HOSTING")
                        .param("renewCycle", "YEARLY")
                        .param("costAmount", "850.000")
                        .param("expiryDate", LocalDate.now().plusDays(60).toString()))
                .andExpect(status().is3xxRedirection());

        SoftwareLicense saved = repo.findAllForRenewalList().stream()
                .filter(r -> "midomax.vn test".equals(r.getName())).findFirst().orElseThrow();
        assertThat(saved.getCostAmount()).as("phải đọc được số tiền có dấu chấm").isEqualTo(850_000L);
        assertThat(saved.getType()).isEqualTo("DOMAIN_HOSTING");
    }

    /** Loại sai phải báo lỗi chứ không âm thầm gán mặc định. */
    @Test
    void loaiKhongHopLeThiKhongTao() throws Exception {
        mockMvc.perform(post("/renewals/save").with(oidcLogin().oidcUser(admin()))
                        .param("name", "khoan loai sai")
                        .param("type", "KHONG_TON_TAI")
                        .param("renewCycle", "YEARLY"))
                .andExpect(status().is3xxRedirection());

        assertThat(repo.findAllForRenewalList())
                .noneMatch(r -> "khoan loai sai".equals(r.getName()));
    }

    /** Bỏ trống quỹ: vẫn gia hạn và ghi lịch sử, chỉ không tạo phiếu chi. */
    @Test
    void giaHanKhongChonQuyThiVanDayNgayVaGhiLichSu() throws Exception {
        LocalDate oldExpiry = LocalDate.now().plusDays(20);
        SoftwareLicense r = given("Kaspersky test", RenewalType.PHAN_MEM, RenewalCycle.YEARLY,
                oldExpiry, 3_000_000L, "kiemthu@midomax.vn");

        mockMvc.perform(post("/renewals/renew").with(oidcLogin().oidcUser(admin()))
                        .param("licenseId", String.valueOf(r.getId()))
                        .param("newExpiry", oldExpiry.plusYears(1).toString())
                        .param("amount", "3000000"))
                .andExpect(status().is3xxRedirection());

        SoftwareLicense after = repo.findById(r.getId()).orElseThrow();
        assertThat(after.getExpiryDate()).isEqualTo(oldExpiry.plusYears(1));
        assertThat(after.getLastAlertDate()).as("phải reset chu kỳ nhắc").isNull();

        List<RenewalHistory> hist = historyRepo.findByLicenseIdOrderByRenewedAtDesc(r.getId());
        assertThat(hist).hasSize(1);
        assertThat(hist.get(0).getOldExpiry()).isEqualTo(oldExpiry);
        assertThat(hist.get(0).getToolExpenseId()).as("không chọn quỹ thì không có phiếu chi").isNull();
    }

    /** Gia hạn khoản đã quá hạn: tính từ hôm nay, không cộng từ ngày đã trôi qua. */
    @Test
    void giaHanKhoanQuaHanThiTinhTuHomNay() throws Exception {
        SoftwareLicense r = given("Domain qua han test", RenewalType.DOMAIN_HOSTING,
                RenewalCycle.YEARLY, LocalDate.now().minusDays(5), 500_000L, "kiemthu@midomax.vn");

        mockMvc.perform(post("/renewals/renew").with(oidcLogin().oidcUser(admin()))
                        .param("licenseId", String.valueOf(r.getId()))
                        .param("amount", "500000"))
                .andExpect(status().is3xxRedirection());

        assertThat(repo.findById(r.getId()).orElseThrow().getExpiryDate())
                .isEqualTo(LocalDate.now().plusYears(1));
    }

    @Test
    void trangLichSuRenderDuoc() throws Exception {
        SoftwareLicense r = given("Khoan co lich su", RenewalType.SSL_CLOUD, RenewalCycle.YEARLY,
                LocalDate.now().plusDays(90), 1_200_000L, "kiemthu@midomax.vn");

        String html = mockMvc.perform(get("/renewals/{id}/history", r.getId())
                        .with(oidcLogin().oidcUser(admin())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("Khoan co lich su");
        assertThat(html).contains("chưa từng được ghi nhận gia hạn");
    }

    /** Khoản đã có lịch sử thì chặn xóa, buộc dùng Ngừng theo dõi — giữ lịch sử khỏi mồ côi. */
    @Test
    void khoanDaGiaHanThiKhongXoaDuoc() throws Exception {
        SoftwareLicense r = given("Khoan khong xoa duoc", RenewalType.BAO_TRI, RenewalCycle.YEARLY,
                LocalDate.now().plusDays(30), 2_000_000L, "kiemthu@midomax.vn");
        mockMvc.perform(post("/renewals/renew").with(oidcLogin().oidcUser(admin()))
                .param("licenseId", String.valueOf(r.getId())).param("amount", "2000000"));

        mockMvc.perform(post("/renewals/delete").with(oidcLogin().oidcUser(admin()))
                        .param("id", String.valueOf(r.getId())))
                .andExpect(status().is3xxRedirection());

        assertThat(repo.findById(r.getId())).as("phải còn nguyên").isPresent();
    }

    /** Không có phân hệ Mạng lẫn Công cụ dụng cụ thì không được xem. */
    @Test
    void userKhongCoPhanHeThiBiChan() throws Exception {
        mockMvc.perform(get("/renewals")
                        .with(oidcLogin().oidcUser(principal("ROLE_USER", "nguoila@midomax.vn"))))
                .andExpect(status().isForbidden());
    }

    /** Link cũ phải còn sống để bookmark và mail đã gửi không chết. */
    @Test
    void linkLicenseCuChuyenHuongSangTrangMoi() throws Exception {
        mockMvc.perform(get("/assets/software-licenses").with(oidcLogin().oidcUser(admin())))
                .andExpect(status().is3xxRedirection());
    }
}

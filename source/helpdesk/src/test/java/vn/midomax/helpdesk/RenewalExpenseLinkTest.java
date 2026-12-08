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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Phần rủi ro nhất của tính năng gia hạn: một cái bấm nút phải đồng thời đẩy ngày,
 * ghi lịch sử, tạo phiếu chi và khấu trừ ngân sách. Sai ở đây là sai SỐ TIỀN, nên
 * phải khoá lại bằng test chứ không tin vào việc thử tay một lần.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RenewalExpenseLinkTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private SoftwareLicenseRepository licenseRepo;
    @Autowired private RenewalHistoryRepository historyRepo;
    @Autowired private ToolExpenseRepository expenseRepo;
    @Autowired private ExpenseFundRepository fundRepo;
    @Autowired private BudgetItemRepository budgetItemRepo;

    private DefaultOidcUser user(String role, String email) {
        OidcIdToken idToken = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "s", "name", email, "email", email));
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority(role)), idToken, "name");
    }

    private DefaultOidcUser admin() {
        return user("ROLE_ADMIN", "kiemthu@midomax.vn");
    }

    private ExpenseFund givenFund(boolean active) {
        ExpenseFund f = new ExpenseFund();
        f.setName("Quy kiem thu gia han");
        f.setAllocatedAmount(50_000_000L);
        f.setActive(active);
        f.setCreatedAt(LocalDateTime.now());
        return fundRepo.save(f);
    }

    private BudgetItem givenBudgetItem(Long fundId) {
        BudgetItem b = new BudgetItem();
        b.setFundId(fundId);
        b.setItemName("Ban quyen ung dung kiem thu");
        b.setCostType("GIA HẠN");
        b.setAllocatedAmount(30_000_000L);
        b.setSpentAmount(0L);
        b.setCreatedAt(LocalDateTime.now());
        return budgetItemRepo.save(b);
    }

    private SoftwareLicense givenLicense(LocalDate expiry, long cost, Long fundId, Long itemId) {
        SoftwareLicense r = new SoftwareLicense();
        r.setName("Adobe CC kiem thu");
        r.setType(RenewalType.PHAN_MEM.name());
        r.setRenewCycle(RenewalCycle.YEARLY.name());
        r.setExpiryDate(expiry);
        r.setCostAmount(cost);
        r.setOwnerUsername("kiemthu@midomax.vn");
        r.setDefaultFundId(fundId);
        r.setBudgetItemId(itemId);
        r.setActive(Boolean.TRUE);
        r.setAlertDays(30);
        return licenseRepo.save(r);
    }

    /** Luồng đầy đủ: đẩy ngày + lịch sử + phiếu chi + khấu trừ ngân sách. */
    @Test
    void giaHanCoChonQuyThiTaoPhieuChiVaKhauTruNganSach() throws Exception {
        ExpenseFund fund = givenFund(true);
        BudgetItem item = givenBudgetItem(fund.getId());
        LocalDate oldExpiry = LocalDate.now().plusDays(15);
        SoftwareLicense r = givenLicense(oldExpiry, 7_000_000L, fund.getId(), item.getId());

        mockMvc.perform(post("/renewals/renew").with(oidcLogin().oidcUser(admin()))
                        .param("licenseId", String.valueOf(r.getId()))
                        .param("amount", "7.000.000")
                        .param("fundId", String.valueOf(fund.getId()))
                        .param("budgetItemId", String.valueOf(item.getId()))
                        .param("invoiceNumber", "HD-KT-001"))
                .andExpect(status().is3xxRedirection());

        assertThat(licenseRepo.findById(r.getId()).orElseThrow().getExpiryDate())
                .as("gia hạn sớm thì cộng từ hạn cũ, không mất ngày đã trả tiền")
                .isEqualTo(oldExpiry.plusYears(1));

        List<ToolExpense> expenses = expenseRepo.findByFundIdOrderByCreatedAtDesc(fund.getId());
        assertThat(expenses).hasSize(1);
        ToolExpense e = expenses.get(0);
        assertThat(e.getAmount()).isEqualTo(7_000_000L);
        assertThat(e.getItemName()).contains("Adobe CC kiem thu");
        assertThat(e.getBudgetItemId()).isEqualTo(item.getId());
        assertThat(e.getInvoiceNumber()).isEqualTo("HD-KT-001");

        assertThat(budgetItemRepo.findById(item.getId()).orElseThrow().getSpentAmount())
                .as("ngân sách phải bị khấu trừ đúng số tiền").isEqualTo(7_000_000L);

        List<RenewalHistory> hist = historyRepo.findByLicenseIdOrderByRenewedAtDesc(r.getId());
        assertThat(hist).hasSize(1);
        assertThat(hist.get(0).getToolExpenseId())
                .as("lịch sử phải trỏ được sang phiếu chi").isEqualTo(e.getId());
    }

    /** Quỹ đã khóa thì chặn, và KHÔNG được đẩy ngày (transaction phải rollback trọn). */
    @Test
    void quyDaKhoaThiKhongGhiGiCa() throws Exception {
        ExpenseFund fund = givenFund(false);
        BudgetItem item = givenBudgetItem(fund.getId());
        LocalDate oldExpiry = LocalDate.now().plusDays(15);
        SoftwareLicense r = givenLicense(oldExpiry, 7_000_000L, fund.getId(), item.getId());

        mockMvc.perform(post("/renewals/renew").with(oidcLogin().oidcUser(admin()))
                        .param("licenseId", String.valueOf(r.getId()))
                        .param("amount", "7000000")
                        .param("fundId", String.valueOf(fund.getId()))
                        .param("budgetItemId", String.valueOf(item.getId())))
                .andExpect(status().is3xxRedirection());

        assertThat(licenseRepo.findById(r.getId()).orElseThrow().getExpiryDate())
                .as("lỗi giữa chừng không được để ngày đã đẩy").isEqualTo(oldExpiry);
        assertThat(historyRepo.findByLicenseIdOrderByRenewedAtDesc(r.getId())).isEmpty();
        assertThat(expenseRepo.findByFundIdOrderByCreatedAtDesc(fund.getId())).isEmpty();
    }

    /** Chọn quỹ mà tiền 0 là phiếu chi vô nghĩa — phải chặn, không ghi gì. */
    @Test
    void chonQuyMaKhongNhapTienThiChan() throws Exception {
        ExpenseFund fund = givenFund(true);
        LocalDate oldExpiry = LocalDate.now().plusDays(15);
        SoftwareLicense r = givenLicense(oldExpiry, 0L, fund.getId(), null);

        mockMvc.perform(post("/renewals/renew").with(oidcLogin().oidcUser(admin()))
                        .param("licenseId", String.valueOf(r.getId()))
                        .param("amount", "0")
                        .param("fundId", String.valueOf(fund.getId())))
                .andExpect(status().is3xxRedirection());

        assertThat(licenseRepo.findById(r.getId()).orElseThrow().getExpiryDate()).isEqualTo(oldExpiry);
        assertThat(expenseRepo.findByFundIdOrderByCreatedAtDesc(fund.getId())).isEmpty();
    }

    /**
     * Người phụ trách bấm được dù KHÔNG có role quản trị. GROUP_HELPDESK cho phân hệ
     * Công cụ dụng cụ nhưng không phải ADMIN/IT/MANAGER — đúng trường hợp cần hỗ trợ:
     * nhân viên được cấp phân hệ qua ma trận phòng ban, tự đi gia hạn khoản của mình.
     */
    @Test
    void nguoiPhuTrachDuocBamGiaHanDuKhongCoRoleQuanTri() throws Exception {
        LocalDate oldExpiry = LocalDate.now().plusDays(15);
        SoftwareLicense r = givenLicense(oldExpiry, 1_000_000L, null, null);
        r.setOwnerUsername("phutrach@midomax.vn");
        licenseRepo.save(r);

        mockMvc.perform(post("/renewals/renew")
                        .with(oidcLogin().oidcUser(user("GROUP_HELPDESK", "phutrach@midomax.vn")))
                        .param("licenseId", String.valueOf(r.getId()))
                        .param("amount", "1000000"))
                .andExpect(status().is3xxRedirection());

        assertThat(licenseRepo.findById(r.getId()).orElseThrow().getExpiryDate())
                .isEqualTo(oldExpiry.plusYears(1));
    }

    /**
     * Cố tình chặn: là người phụ trách nhưng chưa được cấp phân hệ nào thì vẫn không vào
     * được. Hệ quả cần biết — chuông nhắc hạn có link tới /renewals, nên khi gán người
     * phụ trách phải chọn người đã có phân hệ Mạng hoặc Công cụ dụng cụ, không thì họ
     * nhận chuông mà bấm vào không mở được trang.
     */
    @Test
    void nguoiPhuTrachKhongCoPhanHeThiVanBiChan() throws Exception {
        SoftwareLicense r = givenLicense(LocalDate.now().plusDays(15), 1_000_000L, null, null);
        r.setOwnerUsername("khongcophanhe@midomax.vn");
        licenseRepo.save(r);

        mockMvc.perform(post("/renewals/renew")
                        .with(oidcLogin().oidcUser(user("ROLE_USER", "khongcophanhe@midomax.vn")))
                        .param("licenseId", String.valueOf(r.getId()))
                        .param("amount", "1000000"))
                .andExpect(status().isForbidden());
    }

    /**
     * Người phụ trách KHÔNG được ghi phiếu chi nếu không có quyền tài chính.
     * Nếu không chặn, nhân viên được gán phụ trách một gói Internet có thể POST fundId
     * bất kỳ kèm số tiền tùy ý và tạo phiếu chi thật trong sổ tài chính.
     */
    @Test
    void nguoiPhuTrachKhongCoQuyenTaiChinhThiKhongGhiDuocPhieuChi() throws Exception {
        ExpenseFund fund = givenFund(true);
        LocalDate oldExpiry = LocalDate.now().plusDays(15);
        SoftwareLicense r = givenLicense(oldExpiry, 5_000_000L, null, null);
        r.setOwnerUsername("phutrach@midomax.vn");
        licenseRepo.save(r);

        mockMvc.perform(post("/renewals/renew")
                        .with(oidcLogin().oidcUser(user("GROUP_HELPDESK", "phutrach@midomax.vn")))
                        .param("licenseId", String.valueOf(r.getId()))
                        .param("amount", "5000000")
                        .param("fundId", String.valueOf(fund.getId())))
                .andExpect(status().isForbidden());

        assertThat(expenseRepo.findByFundIdOrderByCreatedAtDesc(fund.getId()))
                .as("không được tạo phiếu chi nào").isEmpty();
        assertThat(licenseRepo.findById(r.getId()).orElseThrow().getExpiryDate())
                .as("chặn trước khi làm gì cả").isEqualTo(oldExpiry);
    }

    /**
     * Hạng mục thuộc quỹ khác thì chặn — nếu cho qua, phiếu chi gắn sai hạng mục và
     * BudgetSpentService.refresh im lặng không khấu trừ gì, số liệu sai mà không ai biết.
     */
    @Test
    void hangMucLechQuyThiChan() throws Exception {
        ExpenseFund fundA = givenFund(true);
        ExpenseFund fundB = givenFund(true);
        BudgetItem itemCuaB = givenBudgetItem(fundB.getId());
        LocalDate oldExpiry = LocalDate.now().plusDays(15);
        SoftwareLicense r = givenLicense(oldExpiry, 1_000_000L, null, null);

        mockMvc.perform(post("/renewals/renew").with(oidcLogin().oidcUser(admin()))
                        .param("licenseId", String.valueOf(r.getId()))
                        .param("amount", "1000000")
                        .param("fundId", String.valueOf(fundA.getId()))
                        .param("budgetItemId", String.valueOf(itemCuaB.getId())))
                .andExpect(status().is3xxRedirection());

        assertThat(expenseRepo.findByFundIdOrderByCreatedAtDesc(fundA.getId())).isEmpty();
        assertThat(licenseRepo.findById(r.getId()).orElseThrow().getExpiryDate()).isEqualTo(oldExpiry);
    }

    /**
     * Đăng nhập bằng phần trước dấu @ (form login cho phép) vẫn phải nhận ra là owner.
     * Tài khoản 365 cũng có thể trả về tên hiển thị thay vì email — xem ReporterIdentity.
     */
    @Test
    void ownerKhopCaKhiDangNhapBangPrefixTruocDauA() throws Exception {
        LocalDate oldExpiry = LocalDate.now().plusDays(15);
        SoftwareLicense r = givenLicense(oldExpiry, 1_000_000L, null, null);
        r.setOwnerUsername("phutrach@midomax.vn");
        licenseRepo.save(r);

        mockMvc.perform(post("/renewals/renew")
                        .with(oidcLogin().oidcUser(user("GROUP_HELPDESK", "phutrach")))
                        .param("licenseId", String.valueOf(r.getId()))
                        .param("amount", "1000000"))
                .andExpect(status().is3xxRedirection());

        assertThat(licenseRepo.findById(r.getId()).orElseThrow().getExpiryDate())
                .isEqualTo(oldExpiry.plusYears(1));
    }

    /** Người ngoài, không phải IT cũng không phụ trách, thì bị chặn. */
    @Test
    void nguoiKhongLienQuanThiBiChan() throws Exception {
        SoftwareLicense r = givenLicense(LocalDate.now().plusDays(15), 1_000_000L, null, null);
        r.setOwnerUsername("phutrach@midomax.vn");
        licenseRepo.save(r);

        mockMvc.perform(post("/renewals/renew")
                        .with(oidcLogin().oidcUser(user("ROLE_USER", "nguoila@midomax.vn")))
                        .param("licenseId", String.valueOf(r.getId()))
                        .param("amount", "1000000"))
                .andExpect(status().isForbidden());
    }
}

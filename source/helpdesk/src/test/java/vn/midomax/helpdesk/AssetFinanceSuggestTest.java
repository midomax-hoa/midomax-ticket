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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** API gợi ý tìm kiếm (tối đa 10) cho Tài sản, Sổ hóa đơn và Chi phí theo quỹ. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AssetFinanceSuggestTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AssetRepository assetRepository;
    @Autowired private InvoiceEntryRepository invoiceRepository;
    @Autowired private ExpenseFundRepository fundRepository;
    @Autowired private ToolExpenseRepository expenseRepository;

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub", "name", "Nguoi Tao", "email", "nguoitao@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), token, "name")));
    }

    private Asset asset(String code, String model) {
        Asset a = new Asset();
        a.setInventoryCode(code);
        a.setModel(model);
        a.setStatus("Đang sử dụng");
        return assetRepository.save(a);
    }

    private ExpenseFund fund(String name) {
        ExpenseFund f = new ExpenseFund();
        f.setName(name);
        f.setAllocatedAmount(1_000_000L);
        f.setActive(true);
        f.setCreatedAt(LocalDateTime.now());
        return fundRepository.save(f);
    }

    private ToolExpense expense(Long fundId, String name) {
        ToolExpense e = new ToolExpense();
        e.setFundId(fundId);
        e.setItemName(name);
        e.setAmount(500_000L);
        e.setCreatedAt(LocalDateTime.now());
        return expenseRepository.save(e);
    }

    @Test
    void assetSuggestPutsExactInventoryCodeFirstAndOpensThatAsset() throws Exception {
        asset("ZZQ-1000", "Laptop khác");
        Asset exact = asset("ZZQ-1", "Dell");
        mockMvc.perform(asAdmin(get("/assets/api/suggest").param("q", "zzq-1")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(exact.getId().intValue()))
                .andExpect(jsonPath("$.items[0].url").value(containsString("open=" + exact.getId())))
                .andExpect(jsonPath("$.items[0].badge").value("Đang sử dụng"))
                .andExpect(jsonPath("$.more").value(false));
    }

    @Test
    void assetSuggestCapsAtTenAndFlagsMore() throws Exception {
        for (int i = 0; i < 12; i++) asset("ZZW-" + (100 + i), "Màn hình");
        mockMvc.perform(asAdmin(get("/assets/api/suggest").param("q", "ZZW-")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(10)))
                .andExpect(jsonPath("$.more").value(true));
    }

    @Test
    void blankQueryReturnsEmpty() throws Exception {
        mockMvc.perform(asAdmin(get("/assets/api/suggest").param("q", "   ")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.more").value(false));
    }

    @Test
    void invoiceSuggestFindsByVendorWithFocusUrl() throws Exception {
        InvoiceEntry e = new InvoiceEntry();
        e.setVendor("Nhà cung cấp Zzquux");
        e.setDescription("Phí dịch vụ tháng 12");
        e.setPoRef("PO-ZZ-1");
        e.setSubCategory("Phần mềm");
        e.setAmount(1_250_000L);
        e.setTransDate(LocalDate.of(2026, 12, 1));
        e.setEntryDate(LocalDate.of(2026, 12, 1));
        e.setPeriodKey("2026-12");
        e.setExpenseType("ONE_TIME");
        e.setPaymentStatus("UNPAID");
        e = invoiceRepository.save(e);

        mockMvc.perform(asAdmin(get("/expenses/invoices/api/suggest").param("q", "nha cung cap zzquux")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(e.getId().intValue()))
                .andExpect(jsonPath("$.items[0].title").value("Phí dịch vụ tháng 12"))
                .andExpect(jsonPath("$.items[0].badge").value("Phần mềm"))
                .andExpect(jsonPath("$.items[0].subtitle").value(containsString("1.250.000")))
                .andExpect(jsonPath("$.items[0].url").value(containsString("focus=" + e.getId())));
    }

    @Test
    void fundExpenseSuggestReturnsOnlyThatFundsExpenses() throws Exception {
        ExpenseFund a = fund("Quỹ A");
        ExpenseFund b = fund("Quỹ B");
        ToolExpense inA = expense(a.getId(), "Máy khoan Zzdrill");
        expense(b.getId(), "Máy khoan Zzdrill khác quỹ");

        mockMvc.perform(asAdmin(get("/expenses/fund/" + a.getId() + "/api/suggest").param("q", "zzdrill")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(inA.getId().intValue()))
                .andExpect(jsonPath("$.items[0].title").value(not(containsString("khác quỹ"))));
    }
}

package vn.midomax.helpdesk;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFHeader;
import org.junit.jupiter.api.BeforeEach;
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

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lập biên bản thu hồi thì tài sản phải sang "Thu hồi" và lượt sử dụng của người giữ được khép lại. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AssetReclaimStatusTest {

    private static final String HOLDER = "Nguyễn Văn Zth";

    @Autowired private MockMvc mockMvc;
    @Autowired private AssetRepository assetRepository;
    @Autowired private AssetUsageHistoryRepository historyRepository;
    @Autowired private AssetExcelImportService importService;

    private Asset laptop;
    private Asset monitor;

    @BeforeEach
    void setUp() {
        laptop = saved("ZTH-00001", "Laptop");
        monitor = saved("ZTH-00002", "Màn hình");
    }

    private Asset saved(String code, String type) {
        Asset a = new Asset();
        a.setInventoryCode(code);
        a.setAssetType(type);
        a.setAssignedToName(HOLDER);
        a.setStatus("Đang sử dụng");
        return assetRepository.save(a);
    }

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-admin", "name", "admin", "email", "admin@midomax.vn"));
        return req.with(csrf()).with(oidcLogin().oidcUser(new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), token, "name")));
    }

    private MockHttpServletRequestBuilder reclaim(Asset a) {
        return admin(post("/assets/reclaim").param("ids", String.valueOf(a.getId()))
                .param("reclaimDate", "2026-12-30").param("reason", "NGHI_VIEC"));
    }

    private MockHttpServletRequestBuilder save(Asset a, String status) {
        return admin(post("/assets/save").param("id", String.valueOf(a.getId()))
                .param("inventoryCode", a.getInventoryCode()).param("assetType", a.getAssetType())
                .param("assignedToName", HOLDER).param("status", status));
    }

    private List<AssetUsageHistory> history(Asset a) {
        return historyRepository.findByAssetIdOrderByAssignedDateDesc(a.getId());
    }

    @Test
    void lapBienBan_doiTrangThai_khepLichSu_chiVoiMayDuocChon() throws Exception {
        byte[] docx = mockMvc.perform(reclaim(laptop)
                        .param("accName", "Chuột Logitech").param("accSpec", "").param("accSerial", "")
                        .param("accQuantity", "1").param("accCondition", "Trầy nhẹ"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();

        assertThat(assetRepository.findById(laptop.getId()).orElseThrow().getStatus()).isEqualTo("Thu hồi");
        assertThat(assetRepository.findById(monitor.getId()).orElseThrow().getStatus()).isEqualTo("Đang sử dụng");

        assertThat(history(laptop)).hasSize(1);
        AssetUsageHistory usage = history(laptop).get(0);
        assertThat(usage.getAssignedToName()).isEqualTo(HOLDER);
        assertThat(usage.getReturnedDate().toLocalDate()).isEqualTo(LocalDate.of(2026, 12, 30));
        assertThat(usage.getNote()).contains("Thu hồi - Lý do: Nghỉ việc");

        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(docx))) {
            String tables = doc.getTables().stream().map(t -> t.getText()).collect(Collectors.joining("\n"));
            assertThat(tables).contains(HOLDER, "Chuột Logitech", "Trầy nhẹ");
        }
    }

    @Test
    void taiLaiBienBan_khongDoiNgayTra_khongThemLichSu() throws Exception {
        mockMvc.perform(reclaim(laptop)).andExpect(status().isOk());
        var returned = history(laptop).get(0).getReturnedDate();
        mockMvc.perform(reclaim(laptop)).andExpect(status().isOk());
        assertThat(history(laptop)).hasSize(1);
        assertThat(history(laptop).get(0).getReturnedDate()).isEqualTo(returned);
    }

    @Test
    void khacNguoiGiu_biTuChoi_vaKhongDoiTrangThai() throws Exception {
        monitor.setAssignedToName("Người khác");
        assetRepository.save(monitor);
        mockMvc.perform(reclaim(laptop).param("ids", String.valueOf(monitor.getId())))
                .andExpect(status().isBadRequest());
        assertThat(assetRepository.findById(laptop.getId()).orElseThrow().getStatus()).isEqualTo("Đang sử dụng");
    }

    @Test
    void chonTayThuHoi_khepLichSu_giaoLaiChoNguoiCu_moLuotMoi() throws Exception {
        mockMvc.perform(save(laptop, "Thu hồi")).andExpect(status().is3xxRedirection());
        assertThat(history(laptop)).hasSize(1).allMatch(h -> h.getReturnedDate() != null);

        mockMvc.perform(save(laptop, "Đang sử dụng")).andExpect(status().is3xxRedirection());
        assertThat(history(laptop)).hasSize(2);
        assertThat(history(laptop)).filteredOn(h -> h.getReturnedDate() == null).hasSize(1);
    }

    @Test
    void dungLaiSauKhiSuaChua_vanMoLuotMoi_vaLanThuHoiSauGhiDu() throws Exception {
        mockMvc.perform(reclaim(laptop)).andExpect(status().isOk());
        mockMvc.perform(save(laptop, "Đang sửa")).andExpect(status().is3xxRedirection());
        assertThat(history(laptop)).hasSize(1);
        mockMvc.perform(save(laptop, "Đang sử dụng")).andExpect(status().is3xxRedirection());
        assertThat(history(laptop)).hasSize(2);
        mockMvc.perform(reclaim(laptop)).andExpect(status().isOk());
        assertThat(history(laptop)).hasSize(2).allMatch(h -> h.getReturnedDate() != null);
    }

    @Test
    void giaoLaiCaDotChoNguoiMoi_mayDiKemCungCoLichSu() throws Exception {
        mockMvc.perform(reclaim(laptop).param("ids", String.valueOf(monitor.getId()))).andExpect(status().isOk());
        mockMvc.perform(admin(post("/assets/save").param("id", String.valueOf(laptop.getId()))
                .param("inventoryCode", "ZTH-00001").param("assetType", "Laptop").param("assignedToName", "Người mới")
                .param("status", "Đang sử dụng").param("extraId", String.valueOf(monitor.getId()))
                .param("extraCode", "ZTH-00002").param("extraType", "Màn hình").param("extraManufacturer", "")
                .param("extraModel", "").param("extraSerial", "").param("extraQty", "1")))
                .andExpect(status().is3xxRedirection());
        for (Asset a : List.of(laptop, monitor)) {
            assertThat(history(a)).hasSize(2);
            assertThat(history(a)).filteredOn(h -> h.getReturnedDate() == null)
                    .extracting(AssetUsageHistory::getAssignedToName).containsExactly("Người mới");
        }
    }

    @Test
    void suaTenKhiVanThuHoi_khongThemLuotSuDung() throws Exception {
        mockMvc.perform(reclaim(laptop)).andExpect(status().isOk());
        mockMvc.perform(admin(post("/assets/save").param("id", String.valueOf(laptop.getId()))
                .param("inventoryCode", "ZTH-00001").param("assignedToName", HOLDER + " sửa").param("status", "Thu hồi")))
                .andExpect(status().is3xxRedirection());
        assertThat(history(laptop)).hasSize(1);
    }

    @Test
    void nhapExcel_doiNguoiRoiThuHoi_lichSuDungTungNguoi() {
        importService.importRows(List.of(importRow(null, "Đang sửa")), "admin");
        importService.importRows(List.of(importRow(null, "Thu hồi")), "admin");
        assertThat(history(laptop)).hasSize(1).allMatch(h -> h.getReturnedDate() != null);
        importService.importRows(List.of(importRow("Người mới", "Đang sử dụng")), "admin");
        assertThat(history(laptop)).filteredOn(h -> h.getReturnedDate() == null)
                .extracting(AssetUsageHistory::getAssignedToName).containsExactly("Người mới");
        importService.importRows(List.of(importRow("Người thứ ba", null)), "admin");
        assertThat(history(laptop)).hasSize(3);
        assertThat(history(laptop)).filteredOn(h -> h.getReturnedDate() == null)
                .extracting(AssetUsageHistory::getAssignedToName).containsExactly("Người thứ ba");
    }

    private ExcelService.AssetImportRow importRow(String holder, String status) {
        ExcelService.AssetImportRow row = new ExcelService.AssetImportRow();
        row.inventoryCode = "ZTH-00001";
        row.assignedToName = holder;
        row.status = status;
        return row;
    }

    @Test
    void bienBanBanGiao_diaChiTheoDiaDiemSuDung_thieuThiDung183C() throws Exception {
        assertThat(handoverHeader()).contains("183C Nguyễn Văn Đậu, Phường Bình Lợi Trung")
                .doesNotContain("Trần Quang Khải");
        laptop.setAssignedToLocation("2B Trần Khánh Dư");
        assetRepository.save(laptop);
        assertThat(handoverHeader()).contains("Địa chỉ: 2B Trần Khánh Dư").doesNotContain("183C");
    }

    private String handoverHeader() throws Exception {
        byte[] docx = mockMvc.perform(admin(post("/assets/handover").param("ids", String.valueOf(laptop.getId()))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(docx))) {
            return doc.getHeaderList().stream().map(XWPFHeader::getText).collect(Collectors.joining("\n"));
        }
    }

    @Test
    void trangDanhSach_coTrangThaiThuHoi_vaMucThietBiKemTheo() throws Exception {
        mockMvc.perform(reclaim(laptop)).andExpect(status().isOk());
        String html = mockMvc.perform(admin(get("/assets").param("keyword", "ZTH-00001")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("st-reclaimed\">Thu hồi", "id=\"rc-accessories\"", "<option value=\"Thu hồi\"");
    }
}

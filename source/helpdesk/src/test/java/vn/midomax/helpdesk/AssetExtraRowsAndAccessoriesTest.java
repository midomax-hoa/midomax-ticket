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
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Form tài sản: một dòng "Thêm sản phẩm" không mã vẫn được lưu, ô có dấu phẩy không bị tách.
 * Biên bản bàn giao: phụ kiện chỉ in vào file, không tạo tài sản / mã kiểm kê mới.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AssetExtraRowsAndAccessoriesTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AssetRepository assetRepository;

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-admin", "name", "admin", "email", "admin@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), token, "name")));
    }

    private Asset saveBase() {
        Asset a = new Asset();
        a.setInventoryCode("ZQE-00001");
        a.setAssetType("Laptop");
        a.setAssignedToName("Nguyễn Văn Zq");
        a.setStatus("Đang sử dụng");
        return assetRepository.save(a);
    }

    private MockHttpServletRequestBuilder saveForm(Asset base) {
        return post("/assets/save")
                .param("id", String.valueOf(base.getId()))
                .param("inventoryCode", "ZQE-00001")
                .param("assetType", "Laptop")
                .param("assignedToName", "Nguyễn Văn Zq")
                .param("status", "Đang sử dụng");
    }

    @Test
    void dongTrongMa_laThietBiKemTheo_khongTaoDongMoi_vaKhongTachDauPhay() throws Exception {
        Asset base = saveBase();
        long before = assetRepository.count();

        mockMvc.perform(admin(saveForm(base)
                        .param("extraId", "")
                        .param("extraCode", "")
                        .param("extraType", "Chuột, bàn phím")
                        .param("extraManufacturer", "Logitech")
                        .param("extraModel", "")
                        .param("extraSerial", "")
                        .param("extraQty", "2")))
                .andExpect(status().is3xxRedirection());

        assertThat(assetRepository.count()).isEqualTo(before);
        var items = AssetAccessories.parse(assetRepository.findById(base.getId()).orElseThrow().getAccessoriesJson());
        assertThat(items).hasSize(1);
        assertThat(items.get(0).type()).isEqualTo("Chuột, bàn phím");
        assertThat(items.get(0).manufacturer()).isEqualTo("Logitech");
        assertThat(items.get(0).quantity()).isEqualTo(2);

        // Lưu lại form không còn dòng nào -> bỏ thiết bị kèm theo
        mockMvc.perform(admin(saveForm(base))).andExpect(status().is3xxRedirection());
        assertThat(assetRepository.findById(base.getId()).orElseThrow().getAccessoriesJson()).isNull();
    }

    @Test
    void dongCoMa_luuThanhTaiSanRieng() throws Exception {
        Asset base = saveBase();
        long before = assetRepository.count();

        mockMvc.perform(admin(saveForm(base)
                        .param("extraId", "", "")
                        .param("extraCode", "ZQE-00002", "")
                        .param("extraType", "Màn hình", "Chuột")
                        .param("extraManufacturer", "Dell", "")
                        .param("extraModel", "P2422H", "")
                        .param("extraSerial", "SN1", "")
                        .param("extraQty", "1", "1")))
                .andExpect(status().is3xxRedirection());

        assertThat(assetRepository.count()).isEqualTo(before + 1);
        Asset monitor = assetRepository.findByInventoryCode("ZQE-00002").orElseThrow();
        assertThat(monitor.getAssetType()).isEqualTo("Màn hình");
        assertThat(monitor.getAssignedToName()).isEqualTo("Nguyễn Văn Zq");
        assertThat(AssetAccessories.parse(assetRepository.findById(base.getId()).orElseThrow().getAccessoriesJson()))
                .extracting(AssetAccessories.Item::type).containsExactly("Chuột");
    }

    @Test
    void bienBanBanGiao_phuKienKhongTaoTaiSanMoi() throws Exception {
        Asset base = saveBase();
        long before = assetRepository.count();

        mockMvc.perform(admin(post("/assets/handover")
                        .param("ids", String.valueOf(base.getId()))
                        .param("accName", "Chuột, bàn phím")
                        .param("accSpec", "")
                        .param("accSerial", "")
                        .param("accQuantity", "1")
                        .param("accCondition", "Mới")
                        .param("saveAccessories", "true"))) // cờ cũ: nay bị bỏ qua
                .andExpect(status().isOk());

        assertThat(assetRepository.count()).isEqualTo(before);
    }
}

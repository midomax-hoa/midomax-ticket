package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Ghi dữ liệu nhập Excel: giữ Trạng thái khi file trống, sửa mã lệch đã lưu, báo mã trùng. */
@SpringBootTest
@Transactional
class AssetExcelImportServiceTest {

    @Autowired private AssetExcelImportService importService;
    @Autowired private AssetRepository assetRepository;

    private ExcelService.AssetImportRow row(String code, String details) {
        ExcelService.AssetImportRow r = new ExcelService.AssetImportRow();
        r.inventoryCode = code;
        r.details = details;
        r.inventoryCondition = "sử dụng bình thường";
        return r;
    }

    @Test
    void giuTrangThaiCu_suaMaLech_baoMaTrung() {
        Asset broken = new Asset();
        broken.setInventoryCode("ZQX--00527"); // từng lưu sai dấu gạch
        broken.setStatus("Hỏng");
        assetRepository.save(broken);

        var res = importService.importRows(List.of(
                row("ZQX-00527", "Ultra 5 225H"),
                row("ZQX-00900", "TỦ LẠNH"),
                row("ZQX-00900", "TỦ LẠNH 2")), "tester");

        assertThat(res.created()).isEqualTo(1);
        assertThat(res.duplicateCodes()).containsExactly("ZQX-00900");

        Asset fixed = assetRepository.findById(broken.getId()).orElseThrow();
        assertThat(fixed.getInventoryCode()).isEqualTo("ZQX-00527");
        assertThat(fixed.getStatus()).isEqualTo("Hỏng"); // file không ghi trạng thái -> giữ nguyên
        assertThat(fixed.getDetails()).isEqualTo("Ultra 5 225H");
        assertThat(fixed.getInventoryCondition()).isEqualTo("sử dụng bình thường");

        Asset fresh = assetRepository.findByInventoryCode("ZQX-00900").orElseThrow();
        assertThat(fresh.getStatus()).isEqualTo(AssetExcelImportService.DEFAULT_STATUS);
        assertThat(fresh.getDetails()).isEqualTo("TỦ LẠNH 2");
    }
}

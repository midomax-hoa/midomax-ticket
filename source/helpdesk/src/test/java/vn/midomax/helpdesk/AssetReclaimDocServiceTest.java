package vn.midomax.helpdesk;

import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm tra điền mẫu Word biên bản thu hồi: không cần Spring context hay DB.
 */
class AssetReclaimDocServiceTest {

    private final AssetReclaimDocService service = new AssetReclaimDocService(new AssetHandoverService());

    private Asset asset(String code, String serial, String type, String maker, String spec) {
        Asset a = new Asset();
        a.setInventoryCode(code);
        a.setSerialNumber(serial);
        a.setAssetType(type);
        a.setManufacturer(maker);
        a.setDetails(spec);
        a.setQuantity(1);
        a.setAssignedToName("Lê Bích Ngọc");
        a.setAssignedToPosition("Giám đốc Tài chính");
        a.setAssignedToDepartment("Tài Chính Kế Toán");
        return a;
    }

    private XWPFDocument build(List<Asset> assets, String reason, String other,
                               AssetHandoverService.Accessory... acc) throws Exception {
        List<AssetHandoverService.Accessory> accessories = List.of(acc);
        ByteArrayInputStream in = service.buildReclaimDoc(assets, null, accessories,
                new AssetReclaimDocService.ReclaimInfo(LocalDate.of(2026, 11, 12),
                        "Nguyễn Thành Tín", "IT Helpdesk", "Công nghệ thông tin", null, reason, other));
        return new XWPFDocument(in);
    }

    private XWPFTable assetTable(XWPFDocument doc) {
        return doc.getTables().stream().filter(t -> t.getText().contains("Serial / Mã tài sản"))
                .findFirst().orElseThrow();
    }

    @Test
    void dien_du_thong_tin_va_khong_con_placeholder() throws Exception {
        try (XWPFDocument doc = build(List.of(asset("MDM-00528", "W1N0CX01W031038",
                "Laptop", "Asus", "Ultra 5 225H/ 16GB")), "NGHI_VIEC", null)) {
            String text = new XWPFWordExtractor(doc).getText();
            assertFalse(text.contains("{{"), "Còn placeholder chưa điền:\n" + text);
            assertTrue(text.contains("BIÊN BẢN THU HỒI TÀI SẢN"));
            assertTrue(text.contains("ngày 12 tháng 11 năm 2026"));
            assertTrue(text.contains("Họ và tên: Lê Bích Ngọc"));
            assertTrue(text.contains("Chức vụ: Giám đốc Tài chính"));
            assertTrue(text.contains("Phòng/Bộ phận: Công nghệ thông tin"));
            // IT kiểm tra bỏ trống -> lấy tên người nhận
            assertTrue(text.contains("IT THỰC HIỆN KIỂM TRA: Nguyễn Thành Tín"));
            assertTrue(text.contains("☒ Nghỉ việc"));
            assertTrue(text.contains("☐ Chuyển bộ phận"));

            XWPFTable t = assetTable(doc);
            assertEquals(4, t.getNumberOfRows(), "1 tiêu đề + 1 tài sản + 2 dòng trống");
            assertEquals("1", t.getRow(1).getCell(0).getText());
            assertEquals("Laptop Asus", t.getRow(1).getCell(1).getText());
            assertEquals("W1N0CX01W031038 / MDM-00528", t.getRow(1).getCell(2).getText());
            assertEquals("Ultra 5 225H/ 16GB", t.getRow(1).getCell(3).getText());
            assertEquals("01", t.getRow(1).getCell(4).getText());
            assertEquals("2", t.getRow(2).getCell(0).getText());
            assertEquals("3", t.getRow(3).getCell(0).getText());
        }
    }

    @Test
    void thong_so_nhieu_dong_duoc_xuong_dong_that_trong_word() throws Exception {
        try (XWPFDocument doc = build(List.of(asset("MDM-00001", null, "Laptop", "Dell",
                "i5-1235U\r\n16GB RAM")), null, null)) {
            var run = assetTable(doc).getRow(1).getCell(3).getParagraphs().get(0).getRuns().get(0);
            assertTrue(run.getCTR().getBrList().size() == 1, "Phải có 1 ngắt dòng thật");
            assertFalse(run.text().contains("\r"));
            assertTrue(run.text().contains("i5-1235U") && run.text().contains("16GB RAM"));
        }
    }

    @Test
    void nhieu_tai_san_thi_bo_dong_trong_va_ly_do_khac_ghi_noi_dung() throws Exception {
        List<Asset> assets = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            assets.add(asset("MDM-0000" + i, null, "Màn hình", "Dell", ""));
        }
        try (XWPFDocument doc = build(assets, "KHAC", "Hết hạn thuê")) {
            String text = new XWPFWordExtractor(doc).getText();
            assertFalse(text.contains("{{"));
            assertTrue(text.contains("☒ Khác: Hết hạn thuê"));
            assertFalse(text.contains("☒ Nghỉ việc"));

            XWPFTable t = assetTable(doc);
            assertEquals(5, t.getNumberOfRows(), "1 tiêu đề + 4 tài sản, không còn dòng trống");
            assertEquals("4", t.getRow(4).getCell(0).getText());
            assertEquals("MDM-00004", t.getRow(4).getCell(2).getText());
        }
    }

    @Test
    void thiet_bi_kem_theo_in_tiep_sau_tai_san_kem_ghi_chu() throws Exception {
        try (XWPFDocument doc = build(List.of(asset("MDM-00001", null, "Laptop", "Dell", "")), null, null,
                new AssetHandoverService.Accessory("Chuột Logitech", "M90", "SN-9", "2", "Trầy nhẹ"))) {
            XWPFTable t = assetTable(doc);
            assertEquals(4, t.getNumberOfRows(), "1 tiêu đề + 1 tài sản + 1 kèm theo + 1 dòng trống");
            assertEquals("", t.getRow(1).getCell(6).getText(), "Tài sản chính để trống ghi chú");
            assertEquals("2", t.getRow(2).getCell(0).getText());
            assertEquals("Chuột Logitech", t.getRow(2).getCell(1).getText());
            assertEquals("SN-9", t.getRow(2).getCell(2).getText());
            assertEquals("M90", t.getRow(2).getCell(3).getText());
            assertEquals("02", t.getRow(2).getCell(4).getText());
            assertEquals("Trầy nhẹ", t.getRow(2).getCell(6).getText());
            assertFalse(new XWPFWordExtractor(doc).getText().contains("{{"));
        }
    }

    @Test
    void dia_chi_lay_theo_dia_diem_su_dung_thieu_thi_dung_183C() throws Exception {
        Asset a = asset("MDM-00001", null, "Laptop", "Dell", "");
        for (String place : new String[]{null, " ", "HCM", "VP TP.HCM", "Hồ Chí Minh"}) {
            a.setAssignedToLocation(place);
            try (XWPFDocument doc = build(List.of(a), null, null)) {
                String text = new XWPFWordExtractor(doc).getText();
                assertTrue(text.contains("Địa chỉ: VP TP.HCM – 183C Nguyễn Văn Đậu, Phường Bình Lợi Trung"), text);
                assertTrue(text.contains("tại VP TP.HCM – 183C Nguyễn Văn Đậu, Phường Bình Lợi Trung"), text);
                assertFalse(text.contains("Trần Quang Khải"));
            }
        }
        a.setAssignedToLocation("2B Trần Khánh Dư, Quận 1");
        try (XWPFDocument doc = build(List.of(a), null, null)) {
            String text = new XWPFWordExtractor(doc).getText();
            assertTrue(text.contains("Địa chỉ: 2B Trần Khánh Dư, Quận 1"), text);
            assertTrue(text.contains("tại 2B Trần Khánh Dư, Quận 1, chúng tôi gồm"), text);
            assertFalse(text.contains("183C"));
        }
    }
}

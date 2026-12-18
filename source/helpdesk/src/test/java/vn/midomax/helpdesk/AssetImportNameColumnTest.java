package vn.midomax.helpdesk;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Nhập Excel tài sản: cột "Tên thiết bị" / "Tên tài sản" không bị bỏ qua. */
class AssetImportNameColumnTest {

    private List<ExcelService.AssetImportRow> parse(String[] header, String[]... data) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("Tài sản");
            Row h = s.createRow(0);
            for (int i = 0; i < header.length; i++) h.createCell(i).setCellValue(header[i]);
            for (int r = 0; r < data.length; r++) {
                Row row = s.createRow(r + 1);
                for (int i = 0; i < data[r].length; i++) row.createCell(i).setCellValue(data[r][i]);
            }
            wb.write(out);
            return new ExcelService().parseAssetsFromExcel(new ByteArrayInputStream(out.toByteArray()));
        }
    }

    @Test
    void tenThietBiVaoModelKhiModelTrong() throws Exception {
        var rows = parse(new String[]{"Mã kiểm kê", "Loại tài sản", "Tên thiết bị", "Model"},
                new String[]{"MDM-1", "Máy tính", "Dell Optiplex 3080", ""});
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).assetType).isEqualTo("Máy tính");
        assertThat(rows.get(0).model).isEqualTo("Dell Optiplex 3080");
    }

    @Test
    void tenTaiSanGhepVaoChiTietKhiDaCoModel() throws Exception {
        var rows = parse(new String[]{"Mã kiểm kê", "Tên tài sản", "Model", "Thông tin chi tiết"},
                new String[]{"MDM-2", "Bàn làm việc giám đốc", "BLV-01", "Gỗ sồi"});
        assertThat(rows.get(0).model).isEqualTo("BLV-01");
        assertThat(rows.get(0).details).isEqualTo("Bàn làm việc giám đốc — Gỗ sồi");
    }

    @Test
    void soTheoDoiNhapTay_tieuDe2Tang_maLech_dongNhom_cotKiemKe() throws Exception {
        var rows = parse(new String[]{"STT", "Mã kiểm kê", "Địa điểm văn phòng", "Giao cho", "", "", "Loại tài sản",
                        "Thông tin chi tiết", "Ngày kiểm kê gần nhất", "Người kiểm kê", "Tình trạng TS khi kiểm kê"},
                new String[]{"", "", "", "Họ và tên", "Bộ phận/vị trí", "Địa điểm"},
                new String[]{"[1]", "Column1", "[4]"},
                new String[]{"I/", "VP 188 TRẦN QUANG KHẢI"},
                new String[]{"1", "MDM--00527", "HCM", "Nguyễn Văn A", "Phòng IT", "188 TQK", "Laptop", "Ultra 5 225H", "", "Trần B", "sử dụng bình thường"},
                new String[]{"2", "mdm - 00203", "HCM", "Lê C", "Kho", "Kho HCM", "Máy chấm công", "MÁY CHẤM CÔNG"});
        assertThat(rows).extracting(r -> r.inventoryCode).containsExactly("MDM-00527", "MDM-00203");
        var r = rows.get(0);
        assertThat(r.assignedToName).isEqualTo("Nguyễn Văn A");
        assertThat(r.assignedToDepartment).isEqualTo("Phòng IT");
        assertThat(r.assignedToLocation).isEqualTo("188 TQK");
        assertThat(r.details).isEqualTo("Ultra 5 225H");
        assertThat(r.inventoryBy).isEqualTo("Trần B");
        assertThat(r.inventoryCondition).isEqualTo("sử dụng bình thường");
        assertThat(r.status).isNull(); // tình trạng lúc kiểm kê KHÔNG phải Trạng thái tài sản
    }

    @Test
    void sheetMayTinhBoSungHangChoDungMa() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet main = wb.createSheet("SO_THEO_DOI");
            String[][] m = {{"Mã kiểm kê", "Loại tài sản", "Thông tin chi tiết"}, {"MDM-00093", "Máy tính", "CPU CORE I3"}};
            Sheet pc = wb.createSheet("DS THEO DÕI MÁY TÍNH 2026");
            String[][] p = {{"MÃ TS", "LOẠI TÀI SẢN", "NHÀ SẢN XUẤT", "MODEL"}, {"MDM-00093", "Máy tính", "Xigmatek", "CPU / CORE I3"}};
            fill(main, m);
            fill(pc, p);
            wb.write(out);
            var rows = new ExcelService().parseAssetsFromExcel(new ByteArrayInputStream(out.toByteArray()));
            assertThat(rows).hasSize(1);
            assertThat(rows.get(0).manufacturer).isEqualTo("Xigmatek");
            assertThat(rows.get(0).model).isNull(); // đã có Thông tin chi tiết thì không chép model trùng ý
            assertThat(rows.get(0).details).isEqualTo("CPU CORE I3");
        }
    }

    private static void fill(Sheet s, String[][] data) {
        for (int r = 0; r < data.length; r++) {
            Row row = s.createRow(r);
            for (int i = 0; i < data[r].length; i++) row.createCell(i).setCellValue(data[r][i]);
        }
    }

    @Test
    void khongCoCotTenThiGiuNguyen() throws Exception {
        var rows = parse(new String[]{"Mã kiểm kê", "Loại tài sản", "Model"},
                new String[]{"MDM-3", "Laptop", "E16"});
        assertThat(rows.get(0).model).isEqualTo("E16");
        assertThat(rows.get(0).details).isNull();
    }
}

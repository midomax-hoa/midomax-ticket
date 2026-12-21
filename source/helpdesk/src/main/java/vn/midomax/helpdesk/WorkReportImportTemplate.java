package vn.midomax.helpdesk;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * File mẫu Excel để nhập công việc / dự án cũ vào Theo dõi công việc.
 * Sheet 1 "Nhap cong viec": đúng 1 dòng tiêu đề (HEADERS) + chỗ trống để điền, có sẵn danh sách chọn
 * cho Trạng thái / Ưu tiên. Sheet 2 "Huong dan": luật điền + ví dụ (không bị nhập).
 * Thứ tự cột là "hợp đồng" với WorkReportImportParser — đổi ở đây phải đổi bên đó.
 */
final class WorkReportImportTemplate {

    static final String SHEET = "Nhap cong viec";
    static final List<String> HEADERS = List.of(
            "Dự án *", "Tên công việc *", "Việc cha (trống = việc cha)", "Người phụ trách (tài khoản)",
            "Người theo dõi (tài khoản, cách nhau dấu phẩy)", "Trạng thái", "Tiến độ %",
            "Ngày bắt đầu (dd/MM/yyyy)", "Hạn hoàn thành (dd/MM/yyyy)", "Ngày hoàn thành (dd/MM/yyyy)",
            "Ưu tiên", "Ghi chú / nhật ký");
    static final String[] STATUSES = {"Kế hoạch", "Đang làm", "Hoàn thành", "Để sau"};
    static final String[] PRIORITIES = {"Khẩn cấp", "Cao", "Bình thường", "Thấp"};
    static final int MAX_ROWS = 2000;

    private WorkReportImportTemplate() {
    }

    static byte[] build() throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle head = wb.createCellStyle();
            Font bold = wb.createFont();
            bold.setBold(true);
            bold.setColor(IndexedColors.WHITE.getIndex());
            head.setFont(bold);
            head.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            head.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            head.setWrapText(true);
            head.setVerticalAlignment(VerticalAlignment.CENTER);

            Sheet s = wb.createSheet(SHEET);
            Row r = s.createRow(0);
            r.setHeightInPoints(36);
            for (int i = 0; i < HEADERS.size(); i++) {
                Cell c = r.createCell(i);
                c.setCellValue(HEADERS.get(i));
                c.setCellStyle(head);
                s.setColumnWidth(i, (i == 1 || i == 11 ? 40 : i == 4 ? 30 : 20) * 256);
            }
            s.createFreezePane(0, 1);
            DataValidationHelper dv = s.getDataValidationHelper();
            addList(s, dv, 5, STATUSES);
            addList(s, dv, 10, PRIORITIES);

            Sheet g = wb.createSheet("Huong dan");
            g.setColumnWidth(0, 120 * 256);
            String[] lines = {
                    "HƯỚNG DẪN NHẬP CÔNG VIỆC (chỉ điền ở sheet \"" + SHEET + "\", giữ nguyên dòng tiêu đề, không đổi thứ tự cột)",
                    "• Mỗi dòng là 1 công việc. Bắt buộc: Dự án, Tên công việc.",
                    "• Việc cha: để trống nếu dòng là việc cha. Dòng việc con ghi ĐÚNG tên việc cha (cùng dự án) có trong file.",
                    "• Người phụ trách / theo dõi: tài khoản đăng nhập hoặc email (vd: dev02 hoặc dev02@midomax.vn). Trống = chính bạn.",
                    "• Trạng thái: Kế hoạch / Đang làm / Hoàn thành / Để sau (Để sau chỉ cho việc cha). Trống = Kế hoạch.",
                    "• Tiến độ %: số 0–100. Hoàn thành = 100%. Tiến độ việc cha tự tính theo việc con.",
                    "• Ngày ghi dạng dd/MM/yyyy (vd 15/03/2025) hoặc định dạng ngày của Excel. Ngày hoàn thành dùng chấm đúng/trễ hạn.",
                    "• Ưu tiên: Khẩn cấp / Cao / Bình thường / Thấp.",
                    "• Có dòng sai thì KHÔNG nhập dòng nào — hệ thống báo dòng và lý do để sửa rồi nhập lại. Tối đa " + MAX_ROWS + " dòng.",
                    "",
                    "VÍ DỤ:",
                    "Dự án: Website Kamito | Tên công việc: Làm lại trang chủ | Việc cha: (trống) | Trạng thái: Hoàn thành | Ngày hoàn thành: 20/06/2025",
                    "Dự án: Website Kamito | Tên công việc: Thiết kế banner | Việc cha: Làm lại trang chủ | Người phụ trách: dev02 | Trạng thái: Hoàn thành",
            };
            for (int i = 0; i < lines.length; i++) g.createRow(i).createCell(0).setCellValue(lines[i]);
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static void addList(Sheet s, DataValidationHelper dv, int col, String[] values) {
        DataValidation v = dv.createValidation(dv.createExplicitListConstraint(values),
                new CellRangeAddressList(1, MAX_ROWS, col, col));
        v.setShowErrorBox(true);
        s.addValidationData(v);
    }
}

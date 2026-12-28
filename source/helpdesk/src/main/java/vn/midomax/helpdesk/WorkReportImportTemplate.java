package vn.midomax.helpdesk;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

/**
 * File mẫu Excel để nhập công việc / dự án cũ vào Theo dõi công việc.
 * Sheet 1 "Nhap cong viec": 1 dòng tiêu đề (ghi rõ cột nào bắt buộc) + chỗ trống để điền; chọn từ danh sách:
 * Loại việc, Thuộc việc cha (các việc cha đã điền trong file), Trạng thái, Ưu tiên.
 * Sheet 2 "Huong dan": bảng giải thích từng cột + ví dụ. Sheet "DS viec cha" (ẩn): công thức gom tên việc cha.
 * Thứ tự cột là "hợp đồng" với WorkReportImportParser — đổi ở đây phải đổi bên đó.
 */
final class WorkReportImportTemplate {

    static final String SHEET = "Nhap cong viec";
    static final String PARENT_LIST_SHEET = "DS viec cha";
    static final String PARENT = "Việc cha", CHILD = "Việc con";

    /** need: ghi trong tiêu đề và bảng hướng dẫn; color: đỏ = bắt buộc, cam = tuỳ loại việc, xanh = không bắt buộc. */
    private record Column(String name, String need, IndexedColors color, int width, String help, String example) {
        String header() { return name + "\n(" + need + ")"; }
    }

    private static final String REQUIRED = "BẮT BUỘC", OPTIONAL = "không bắt buộc";
    private static final IndexedColors RED = IndexedColors.DARK_RED, ORANGE = IndexedColors.BROWN, NAVY = IndexedColors.DARK_BLUE;

    private static final List<Column> COLUMNS = List.of(
            new Column("Loại việc", REQUIRED, RED, 16, "Bấm mũi tên trong ô để chọn: Việc cha hoặc Việc con.", "Việc con"),
            new Column("Dự án", "BẮT BUỘC với việc cha", ORANGE, 24, "Việc con để trống thì tự lấy dự án của việc cha.", "Website Kamito"),
            new Column("Tên công việc", REQUIRED, RED, 40, "Tên của chính việc ở dòng này.", "Thiết kế banner"),
            new Column("Thuộc việc cha", "BẮT BUỘC với việc con", ORANGE, 34, "Chọn trong danh sách các việc cha đã điền ở file này. Dòng là Việc cha thì để trống.", "Làm lại trang chủ"),
            new Column("Người phụ trách", OPTIONAL, NAVY, 22, "Tài khoản đăng nhập hoặc email. Trống = chính bạn.", "dev02"),
            new Column("Người theo dõi", OPTIONAL, NAVY, 26, "Tài khoản hoặc email, nhiều người cách nhau dấu phẩy.", "dev01, dev03"),
            new Column("Trạng thái", OPTIONAL, NAVY, 18, "Chọn trong danh sách. Trống = Kế hoạch. \"Để sau\" chỉ dùng cho việc cha.", "Đang làm"),
            new Column("Tiến độ %", OPTIONAL, NAVY, 16, "Số từ 0 đến 100. Trống = 0. Việc cha có việc con thì tự tính theo việc con.", "40"),
            new Column("Ngày bắt đầu", OPTIONAL, NAVY, 18, "Dạng dd/MM/yyyy. Trống = ngày nhập file.", "01/03/2025"),
            new Column("Hạn hoàn thành", OPTIONAL, NAVY, 18, "Dạng dd/MM/yyyy, không trước Ngày bắt đầu.", "30/06/2025"),
            new Column("Ngày hoàn thành", OPTIONAL, NAVY, 18, "Dạng dd/MM/yyyy. Chỉ điền khi việc đã xong, dùng để chấm đúng / trễ hạn.", "20/06/2025"),
            new Column("Ưu tiên", OPTIONAL, NAVY, 16, "Chọn trong danh sách. Trống = Bình thường.", "Cao"),
            new Column("Ghi chú / nhật ký", OPTIONAL, NAVY, 40, "Ghi gì cũng được.", "Xong đợt 1"));

    static final List<String> HEADERS = COLUMNS.stream().map(Column::header).toList();

    /** Tiêu đề file mẫu trước 24/12/2026 (chưa có cột Loại việc) — vẫn nhận để người đã điền dở không phải làm lại. */
    static final List<String> OLD_HEADERS = List.of(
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
            Sheet s = wb.createSheet(SHEET);
            Row r = s.createRow(0);
            r.setHeightInPoints(48);
            for (int i = 0; i < COLUMNS.size(); i++) {
                Column col = COLUMNS.get(i);
                Cell c = r.createCell(i);
                c.setCellValue(col.header());
                c.setCellStyle(headStyle(wb, col.color()));
                s.setColumnWidth(i, col.width() * 256);
            }
            s.createFreezePane(0, 1);
            guideSheet(wb);
            parentListSheet(wb);

            DataValidationHelper dv = s.getDataValidationHelper();
            for (int i = 0; i < COLUMNS.size(); i++) {
                DataValidationConstraint rule = switch (i) {
                    case 0 -> dv.createExplicitListConstraint(new String[]{PARENT, CHILD});
                    // Danh sách dài đúng bằng số việc cha đang có trong file
                    case 3 -> dv.createFormulaListConstraint("OFFSET('" + PARENT_LIST_SHEET + "'!$B$2,0,0,MAX(1,'"
                            + PARENT_LIST_SHEET + "'!$A$" + (MAX_ROWS + 1) + "),1)");
                    case 6 -> dv.createExplicitListConstraint(STATUSES);
                    case 11 -> dv.createExplicitListConstraint(PRIORITIES);
                    default -> null;
                };
                addRule(s, dv, i, rule);
            }
            highlightMissing(s);
            wb.setForceFormulaRecalculation(true);
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static CellStyle headStyle(Workbook wb, IndexedColors color) {
        CellStyle head = wb.createCellStyle();
        Font bold = wb.createFont();
        bold.setBold(true);
        bold.setColor(IndexedColors.WHITE.getIndex());
        head.setFont(bold);
        head.setFillForegroundColor(color.getIndex());
        head.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        head.setWrapText(true);
        head.setAlignment(HorizontalAlignment.CENTER);
        head.setVerticalAlignment(VerticalAlignment.CENTER);
        return head;
    }

    /** Danh sách chọn (nếu có) + khung chú thích hiện khi bấm vào ô. */
    private static void addRule(Sheet s, DataValidationHelper dv, int col, DataValidationConstraint list) {
        Column c = COLUMNS.get(col);
        DataValidationConstraint rule = list != null ? list : dv.createCustomConstraint("TRUE");
        DataValidation v = dv.createValidation(rule, new CellRangeAddressList(1, MAX_ROWS, col, col));
        v.createPromptBox(c.name() + " — " + c.need(), c.help());
        v.setShowPromptBox(true);
        v.setShowErrorBox(list != null);
        if (list != null) v.createErrorBox("Chưa đúng danh sách", "Hãy bấm mũi tên trong ô để chọn.");
        s.addValidationData(v);
    }

    /** Dòng đã điền mà ô bắt buộc còn trống → tô hồng; ô không cần điền (việc cha của Việc cha) → tô xám. */
    private static void highlightMissing(Sheet s) {
        String used = "COUNTA($A2:$M2)>0";
        colorWhen(s, "A", "AND(" + used + ",$A2=\"\")", IndexedColors.ROSE);
        colorWhen(s, "B", "AND(" + used + ",$A2<>\"" + CHILD + "\",$B2=\"\")", IndexedColors.ROSE);
        colorWhen(s, "C", "AND(" + used + ",$C2=\"\")", IndexedColors.ROSE);
        colorWhen(s, "D", "AND($A2=\"" + CHILD + "\",$D2=\"\")", IndexedColors.ROSE);
        colorWhen(s, "D", "$A2=\"" + PARENT + "\"", IndexedColors.GREY_25_PERCENT);
    }

    private static void colorWhen(Sheet s, String col, String formula, IndexedColors color) {
        SheetConditionalFormatting cf = s.getSheetConditionalFormatting();
        ConditionalFormattingRule rule = cf.createConditionalFormattingRule(formula);
        PatternFormatting fill = rule.createPatternFormatting();
        fill.setFillBackgroundColor(color.getIndex());
        fill.setFillPattern(PatternFormatting.SOLID_FOREGROUND);
        cf.addConditionalFormatting(new CellRangeAddress[]{
                CellRangeAddress.valueOf(col + "2:" + col + (MAX_ROWS + 1))}, rule);
    }

    /**
     * Cột A: số việc cha đếm dồn tới dòng đó; cột B: tên việc cha thứ 1, 2, 3...
     * Dùng INDEX cả cột + ROW() để người dùng xoá / chèn dòng không làm hỏng công thức.
     */
    private static void parentListSheet(Workbook wb) {
        Sheet p = wb.createSheet(PARENT_LIST_SHEET);
        p.createRow(0).createCell(0).setCellValue(0);
        String type = "INDEX('" + SHEET + "'!$A:$A,ROW())", title = "INDEX('" + SHEET + "'!$C:$C,ROW())";
        for (int i = 1; i <= MAX_ROWS; i++) {
            Row r = p.createRow(i);
            r.createCell(0).setCellFormula("A" + i + "+IF(AND(" + type + "=\"" + PARENT + "\"," + title + "<>\"\"),1,0)");
            r.createCell(1).setCellFormula("IFERROR(INDEX('" + SHEET + "'!$C:$C,MATCH(ROW()-1,$A$2:$A$" + (MAX_ROWS + 1) + ",0)+1),\"\")");
        }
        wb.setSheetHidden(wb.getSheetIndex(p), true);
    }

    private static void guideSheet(Workbook wb) {
        Sheet g = wb.createSheet("Huong dan");
        int[] widths = {22, 26, 80, 24};
        for (int i = 0; i < widths.length; i++) g.setColumnWidth(i, widths[i] * 256);
        int n = 0;
        for (String line : new String[]{
                "HƯỚNG DẪN: chỉ điền ở sheet \"" + SHEET + "\", giữ nguyên dòng tiêu đề và thứ tự cột. Mỗi dòng là 1 công việc.",
                "Bước 1: điền các dòng Việc cha trước. Bước 2: thêm dòng Việc con, rồi chọn việc cha của nó ở cột \"Thuộc việc cha\".",
                "Ô bắt buộc còn thiếu sẽ tô hồng. Có dòng sai thì KHÔNG nhập dòng nào, hệ thống báo dòng và lý do để sửa. Tối đa " + MAX_ROWS + " dòng.",
                "Màu tiêu đề: đỏ = bắt buộc, nâu = bắt buộc tuỳ loại việc, xanh = không bắt buộc.", ""}) {
            g.createRow(n++).createCell(0).setCellValue(line);
        }
        row(g, n++, headStyle(wb, NAVY), "Cột", "Bắt buộc?", "Cách điền", "Ví dụ");
        for (Column c : COLUMNS) row(g, n++, null, c.name(), c.need(), c.help(), c.example());
        n++;
        g.createRow(n++).createCell(0).setCellValue("VÍ DỤ 1 việc cha có 2 việc con:");
        row(g, n++, headStyle(wb, NAVY), "Loại việc", "Dự án", "Tên công việc", "Thuộc việc cha");
        row(g, n++, null, PARENT, "Website Kamito", "Làm lại trang chủ", "");
        row(g, n++, null, CHILD, "", "Thiết kế banner", "Làm lại trang chủ");
        row(g, n, null, CHILD, "", "Viết nội dung", "Làm lại trang chủ");
    }

    private static void row(Sheet g, int at, CellStyle style, String... values) {
        Row r = g.createRow(at);
        for (int i = 0; i < values.length; i++) {
            Cell c = r.createCell(i);
            c.setCellValue(values[i]);
            if (style != null) c.setCellStyle(style);
        }
    }
}

package vn.midomax.helpdesk;

import org.apache.poi.ss.usermodel.*;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Đọc file nhập công việc theo đúng mẫu WorkReportImportTemplate. Kiểm tra định dạng từng ô
 * (bắt buộc, trạng thái, %, ngày, ưu tiên); lỗi gom vào errors kèm số dòng Excel để người dùng sửa.
 * Luật cần dữ liệu hệ thống (tài khoản, việc cha) nằm ở WorkReportImportService.
 */
final class WorkReportImportParser {

    /** Một dòng hợp lệ về định dạng. status/priority đã đổi sang mã hệ thống. */
    record Line(int excelRow, String project, String title, String parent, String assignee, String watchers,
                String status, Integer progress, LocalDate start, LocalDate due, LocalDate done,
                String priority, String note) {
    }

    record Parsed(List<Line> lines, List<String> errors) {
    }

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final DataFormatter FMT = new DataFormatter(Locale.ROOT);

    private WorkReportImportParser() {
    }

    static Parsed parse(InputStream in) throws IOException {
        List<Line> lines = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        try (Workbook wb = WorkbookFactory.create(in)) {
            Sheet s = wb.getSheet(WorkReportImportTemplate.SHEET);
            if (s == null || !headerOk(s.getRow(0))) {
                errors.add("File không đúng mẫu: hãy tải \"File mẫu\" của hệ thống, giữ nguyên sheet \""
                        + WorkReportImportTemplate.SHEET + "\" và dòng tiêu đề.");
                return new Parsed(lines, errors);
            }
            for (int i = 1; i <= s.getLastRowNum(); i++) {
                Row r = s.getRow(i);
                if (r == null || blankRow(r)) continue;
                if (lines.size() + errors.size() >= WorkReportImportTemplate.MAX_ROWS) {
                    errors.add("File quá " + WorkReportImportTemplate.MAX_ROWS + " dòng, hãy chia nhỏ.");
                    break;
                }
                List<String> rowErr = new ArrayList<>();
                int n = i + 1;
                String project = text(r, 0), title = text(r, 1);
                if (project.isEmpty()) rowErr.add("thiếu Dự án");
                if (title.isEmpty()) rowErr.add("thiếu Tên công việc");
                String status = status(text(r, 5), rowErr);
                Integer progress = percent(text(r, 6), rowErr);
                LocalDate start = date(r, 7, "Ngày bắt đầu", rowErr);
                LocalDate due = date(r, 8, "Hạn hoàn thành", rowErr);
                LocalDate done = date(r, 9, "Ngày hoàn thành", rowErr);
                String priority = priority(text(r, 10), rowErr);
                if (start != null && due != null && due.isBefore(start)) rowErr.add("Hạn hoàn thành trước Ngày bắt đầu");
                if (rowErr.isEmpty()) {
                    lines.add(new Line(n, project, title, text(r, 2), text(r, 3), text(r, 4), status, progress,
                            start, due, done, priority, text(r, 11)));
                } else {
                    errors.add("Dòng " + n + ": " + String.join("; ", rowErr));
                }
            }
        } catch (IOException | RuntimeException e) {
            errors.add("Không đọc được file Excel (.xlsx): " + e.getMessage());
        }
        if (lines.isEmpty() && errors.isEmpty()) errors.add("File chưa có dòng công việc nào.");
        return new Parsed(lines, errors);
    }

    private static boolean headerOk(Row h) {
        if (h == null) return false;
        List<String> want = WorkReportImportTemplate.HEADERS;
        for (int i = 0; i < want.size(); i++) if (!key(text(h, i)).equals(key(want.get(i)))) return false;
        return true;
    }

    private static boolean blankRow(Row r) {
        for (int i = 0; i < WorkReportImportTemplate.HEADERS.size(); i++) if (!text(r, i).isEmpty()) return false;
        return true;
    }

    static String text(Row r, int col) {
        Cell c = r.getCell(col);
        return c == null ? "" : FMT.formatCellValue(c).trim();
    }

    /** So khớp không dấu, không phân biệt hoa thường, bỏ khoảng trắng thừa. */
    static String key(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }

    private static String status(String v, List<String> err) {
        switch (key(v)) {
            case "", "ke hoach", "planning", "can lam": return "PLANNING";
            case "dang lam", "dang trien khai", "progress": return "PROGRESS";
            case "hoan thanh", "completed", "xong": return "COMPLETED";
            case "de sau", "backlog": return WorkReport.STATUS_BACKLOG;
            default: err.add("Trạng thái \"" + v + "\" không hợp lệ (Kế hoạch / Đang làm / Hoàn thành / Để sau)"); return null;
        }
    }

    private static String priority(String v, List<String> err) {
        switch (key(v)) {
            case "": return null;
            case "khan cap", "khan", "urgent": return "URGENT";
            case "cao", "high": return "HIGH";
            case "binh thuong", "normal": return "NORMAL";
            case "thap", "low": return "LOW";
            default: err.add("Ưu tiên \"" + v + "\" không hợp lệ (Khẩn cấp / Cao / Bình thường / Thấp)"); return null;
        }
    }

    private static Integer percent(String v, List<String> err) {
        if (v.isEmpty()) return null;
        try {
            double d = Double.parseDouble(v.replace("%", "").replace(',', '.').trim());
            int p = (int) Math.round(d);
            if (p < 0 || p > 100) throw new NumberFormatException();
            return p;
        } catch (NumberFormatException e) {
            err.add("Tiến độ \"" + v + "\" phải là số 0–100");
            return null;
        }
    }

    private static LocalDate date(Row r, int col, String label, List<String> err) {
        Cell c = r.getCell(col);
        if (c == null) return null;
        try {
            if (c.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
                return c.getLocalDateTimeCellValue().toLocalDate();
            }
        } catch (RuntimeException ignored) {
            // rơi xuống đọc dạng chữ
        }
        String v = text(r, col);
        if (v.isEmpty()) return null;
        try {
            return LocalDate.parse(v.replace('-', '/').replace('.', '/'), DMY);
        } catch (RuntimeException e) {
            err.add(label + " \"" + v + "\" phải dạng dd/MM/yyyy");
            return null;
        }
    }
}

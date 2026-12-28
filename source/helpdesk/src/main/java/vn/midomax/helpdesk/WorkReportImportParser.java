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

    /**
     * Một dòng hợp lệ về định dạng. status/priority đã đổi sang mã hệ thống.
     * parent trống = việc cha; project trống = việc con lấy theo dự án của việc cha.
     */
    record Line(int excelRow, String project, String title, String parent, String assignee, String watchers,
                String status, Integer progress, LocalDate start, LocalDate due, LocalDate done,
                String priority, String note) {
    }

    record Parsed(List<Line> lines, List<String> errors) {
    }

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final DataFormatter FMT = new DataFormatter(Locale.ROOT);
    static {
        FMT.setUseCachedValuesForFormulaCells(true); // ô công thức (vd =B2) → lấy giá trị đã tính, không lấy chữ công thức
    }

    private WorkReportImportParser() {
    }

    static Parsed parse(InputStream in) throws IOException {
        List<Line> lines = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        try (Workbook wb = WorkbookFactory.create(in)) {
            Sheet s = wb.getSheet(WorkReportImportTemplate.SHEET);
            boolean oldFile = s != null && headerOk(s.getRow(0), WorkReportImportTemplate.OLD_HEADERS);
            if (s == null || !oldFile && !headerOk(s.getRow(0), WorkReportImportTemplate.HEADERS)) {
                errors.add("File không đúng mẫu: hãy tải \"File mẫu\" của hệ thống, giữ nguyên sheet \""
                        + WorkReportImportTemplate.SHEET + "\" và dòng tiêu đề.");
                return new Parsed(lines, errors);
            }
            int o = oldFile ? 0 : 1; // file mẫu cũ không có cột Loại việc ở đầu
            for (int i = 1; i <= s.getLastRowNum(); i++) {
                Row r = s.getRow(i);
                if (r == null || blankRow(r, o)) continue;
                if (lines.size() + errors.size() >= WorkReportImportTemplate.MAX_ROWS) {
                    errors.add("File quá " + WorkReportImportTemplate.MAX_ROWS + " dòng, hãy chia nhỏ.");
                    break;
                }
                List<String> rowErr = new ArrayList<>();
                int n = i + 1;
                String project = text(r, o), title = text(r, o + 1), parent = text(r, o + 2);
                boolean child = oldFile ? !parent.isEmpty() : isChild(text(r, 0), parent, rowErr);
                if (project.isEmpty() && (oldFile || !child)) rowErr.add("thiếu Dự án");
                if (title.isEmpty()) rowErr.add("thiếu Tên công việc");
                tooLong("Dự án", project, rowErr);
                tooLong("Tên công việc", title, rowErr);
                tooLong("Người theo dõi", text(r, o + 4), rowErr);
                String status = status(text(r, o + 5), rowErr);
                Integer progress = percent(text(r, o + 6), rowErr);
                LocalDate start = date(r, o + 7, "Ngày bắt đầu", rowErr);
                LocalDate due = date(r, o + 8, "Hạn hoàn thành", rowErr);
                LocalDate done = date(r, o + 9, "Ngày hoàn thành", rowErr);
                String priority = priority(text(r, o + 10), rowErr);
                if (start != null && due != null && due.isBefore(start)) rowErr.add("Hạn hoàn thành trước Ngày bắt đầu");
                if (rowErr.isEmpty()) {
                    lines.add(new Line(n, project, title, parent, text(r, o + 3), text(r, o + 4), status, progress,
                            start, due, done, priority, text(r, o + 11)));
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

    /** Loại việc phải khớp với ô Thuộc việc cha, để không nhập nhầm việc con thành việc cha. */
    private static boolean isChild(String type, String parent, List<String> err) {
        switch (key(type)) {
            case "viec cha":
                if (!parent.isEmpty()) err.add("là Việc cha thì để trống cột Thuộc việc cha (hoặc đổi Loại việc thành Việc con)");
                return false;
            case "viec con":
                if (parent.isEmpty()) err.add("là Việc con thì phải chọn Thuộc việc cha");
                return true;
            case "": err.add("thiếu Loại việc (chọn Việc cha hoặc Việc con)"); return !parent.isEmpty();
            default: err.add("Loại việc \"" + type + "\" không hợp lệ (Việc cha / Việc con)"); return !parent.isEmpty();
        }
    }

    private static boolean headerOk(Row h, List<String> want) {
        if (h == null) return false;
        for (int i = 0; i < want.size(); i++) if (!key(text(h, i)).equals(key(want.get(i)))) return false;
        return true;
    }

    /** Dòng trống. Không tính cột Loại việc (from = 1): kéo sẵn "Việc cha / Việc con" xuống cả cột thì các dòng chưa điền gì vẫn là trống. */
    private static boolean blankRow(Row r, int from) {
        for (int i = from; i < WorkReportImportTemplate.HEADERS.size(); i++) if (!text(r, i).isEmpty()) return false;
        return true;
    }

    /** Cột chữ trong DB dài tối đa 255 ký tự: báo theo dòng thay vì để lỗi DB làm hỏng cả lần nhập. */
    private static void tooLong(String label, String v, List<String> err) {
        if (v.length() > 255) err.add(label + " dài quá 255 ký tự");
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

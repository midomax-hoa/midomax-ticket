package vn.midomax.helpdesk;

import org.apache.poi.xwpf.usermodel.*;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRow;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sinh "BIÊN BẢN THU HỒI TÀI SẢN" (.docx) bằng cách điền vào file mẫu Word thật của công ty
 * (resources/docx-templates/bien-ban-thu-hoi-tai-san.docx), nên định dạng giữ đúng như mẫu.
 *
 * File mẫu chứa placeholder {{...}}, mỗi placeholder nằm gọn trong một run.
 * Đổi mẫu mới thì chạy lại script tạo placeholder, không phải sửa code này.
 */
@Service
public class AssetReclaimDocService {

    private static final String TEMPLATE = "docx-templates/bien-ban-thu-hoi-tai-san.docx";

    /** Chỗ trống để điền tay khi thiếu dữ liệu. */
    private static final String BLANK = "……………………";

    private static final String CHECKED = "☒";
    private static final String UNCHECKED = "☐";

    /** Số dòng tối thiểu của bảng tài sản — thừa thì để trống cho ghi tay phụ kiện. */
    private static final int MIN_ROWS = 3;

    /** Mã lý do (giá trị gửi từ form) -> placeholder ô tick tương ứng trong mẫu. */
    public static final Map<String, String> REASONS = Map.of(
            "NGHI_VIEC", "{{R_NGHI_VIEC}}",
            "CHUYEN_BP", "{{R_CHUYEN_BP}}",
            "THAY_THE", "{{R_THAY_THE}}",
            "SUA_CHUA", "{{R_SUA_CHUA}}",
            "DIEU_CHUYEN", "{{R_DIEU_CHUYEN}}",
            "KHAC", "{{R_KHAC}}");

    /** Mã lý do -> chữ ghi vào lịch sử sử dụng tài sản. */
    public static final Map<String, String> REASON_LABELS = Map.of(
            "NGHI_VIEC", "Nghỉ việc",
            "CHUYEN_BP", "Chuyển bộ phận",
            "THAY_THE", "Thay thế",
            "SUA_CHUA", "Sửa chữa/BH",
            "DIEU_CHUYEN", "Điều chuyển",
            "KHAC", "Khác");

    /** Thông tin nhập trên form lập biên bản (không lưu DB). */
    public record ReclaimInfo(LocalDate date, String receiverName, String receiverPosition,
                              String receiverDepartment, String itName, String reason, String reasonOther) {
    }

    private final AssetHandoverService handoverService;

    public AssetReclaimDocService(AssetHandoverService handoverService) {
        this.handoverService = handoverService;
    }

    /**
     * @param assets      các tài sản thu hồi, cùng một người đang sử dụng (bên giao lấy từ tài sản đầu)
     * @param accessories thiết bị kèm theo, có thể rỗng; tình trạng nhập trên form in ở cột Ghi chú
     */
    public ByteArrayInputStream buildReclaimDoc(List<Asset> assets, Map<Long, AssetCategory> categoryById,
                                                List<AssetHandoverService.Accessory> accessories,
                                                ReclaimInfo info) throws IOException {
        if (assets == null || assets.isEmpty()) {
            throw new IllegalArgumentException("Cần ít nhất một tài sản để lập biên bản thu hồi.");
        }
        Asset first = assets.get(0);
        LocalDate date = info.date() != null ? info.date() : LocalDate.now();

        Map<String, String> values = new HashMap<>();
        values.put("{{DAY}}", String.format("%02d", date.getDayOfMonth()));
        values.put("{{MONTH}}", String.format("%02d", date.getMonthValue()));
        values.put("{{YEAR}}", String.valueOf(date.getYear()));
        values.put("{{ADDRESS}}", AssetDocAddress.of(assets));
        values.put("{{GIVER_NAME}}", nvl(first.getAssignedToName()));
        values.put("{{GIVER_POSITION}}", nvl(first.getAssignedToPosition()));
        values.put("{{GIVER_DEPT}}", nvl(first.getAssignedToDepartment()));
        values.put("{{RECEIVER_NAME}}", nvl(info.receiverName()));
        values.put("{{RECEIVER_POSITION}}", nvl(info.receiverPosition()));
        values.put("{{RECEIVER_DEPT}}", nvl(info.receiverDepartment()));
        values.put("{{IT_NAME}}", nvl(info.itName() != null && !info.itName().isBlank()
                ? info.itName() : info.receiverName()));
        REASONS.forEach((code, ph) -> values.put(ph, code.equals(info.reason()) ? CHECKED : UNCHECKED));
        boolean other = "KHAC".equals(info.reason()) && info.reasonOther() != null && !info.reasonOther().isBlank();
        values.put("{{R_OTHER_TEXT}}", other ? info.reasonOther().trim() : "……………");

        ClassPathResource tpl = new ClassPathResource(TEMPLATE);
        try (InputStream in = tpl.getInputStream();
             XWPFDocument doc = new XWPFDocument(in);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            fillAssetTable(doc, handoverService.buildRows(assets, categoryById, accessories), assets.size());
            for (XWPFParagraph p : doc.getParagraphs()) replaceIn(p, values);
            for (XWPFTable t : doc.getTables()) {
                for (XWPFTableRow r : t.getRows()) {
                    for (XWPFTableCell c : r.getTableCells()) {
                        for (XWPFParagraph p : c.getParagraphs()) replaceIn(p, values);
                    }
                }
            }
            doc.write(out);
            return new ByteArrayInputStream(out.toByteArray());
        }
    }

    /**
     * Nhân bản dòng mẫu ({{NAME}}) cho từng tài sản, rồi bỏ dòng mẫu. Các dòng trống sẵn
     * có trong mẫu được đánh lại STT và chỉ giữ đủ để bảng có ít nhất {@link #MIN_ROWS} dòng.
     * Chỉ thiết bị kèm theo (từ dòng assetCount) mới in ghi chú: tài sản chính chỉ có trạng thái
     * trong hệ thống, hiện trạng thật do người kiểm tra tick tay.
     */
    private void fillAssetTable(XWPFDocument doc, List<AssetHandoverService.DocRow> rows, int assetCount) {
        for (XWPFTable table : doc.getTables()) {
            int tplIdx = indexOfRowContaining(table, "{{NAME}}");
            if (tplIdx < 0) continue;

            XWPFTableRow tplRow = table.getRow(tplIdx);
            int pos = tplIdx + 1;
            for (int n = 0; n < rows.size(); n++) {
                AssetHandoverService.DocRow r = rows.get(n);
                // Điền trên bản sao TRƯỚC khi chèn: addRow() chép XML vào bảng nên sửa sau sẽ không ăn
                XWPFTableRow copy = new XWPFTableRow((CTRow) tplRow.getCtRow().copy(), table);
                Map<String, String> cells = Map.of(
                        "{{STT}}", r.stt(), "{{NAME}}", r.name(), "{{SERIAL}}", r.serial(),
                        "{{SPEC}}", r.spec(), "{{QTY}}", formatQty(r.quantity()),
                        "{{NOTE}}", n < assetCount ? "" : r.condition());
                for (XWPFTableCell c : copy.getTableCells()) {
                    for (XWPFParagraph p : c.getParagraphs()) replaceIn(p, cells);
                }
                table.addRow(copy, pos++);
            }
            table.removeRow(tplIdx);

            // Dòng trống có sẵn của mẫu nằm ngay sau các dòng tài sản
            int firstBlank = tplIdx + rows.size();
            int keepBlank = Math.max(0, MIN_ROWS - rows.size());
            while (table.getNumberOfRows() > firstBlank + keepBlank) {
                table.removeRow(table.getNumberOfRows() - 1);
            }
            for (int i = firstBlank; i < table.getNumberOfRows(); i++) {
                setFirstCellText(table.getRow(i), String.valueOf(rows.size() + (i - firstBlank) + 1));
            }
            return;
        }
    }

    private int indexOfRowContaining(XWPFTable table, String marker) {
        for (int i = 0; i < table.getNumberOfRows(); i++) {
            for (XWPFTableCell c : table.getRow(i).getTableCells()) {
                if (c.getText().contains(marker)) return i;
            }
        }
        return -1;
    }

    /** Ghi STT vào ô đầu, giữ định dạng của run có sẵn. */
    private void setFirstCellText(XWPFTableRow row, String text) {
        XWPFParagraph p = row.getCell(0).getParagraphs().get(0);
        List<XWPFRun> runs = p.getRuns();
        if (runs.isEmpty()) {
            p.createRun().setText(text);
            return;
        }
        runs.get(0).setText(text, 0);
        for (int i = runs.size() - 1; i > 0; i--) p.removeRun(i);
    }

    /** Thay placeholder trong từng run (mẫu đã bảo đảm mỗi placeholder nằm trong 1 run). */
    private void replaceIn(XWPFParagraph p, Map<String, String> values) {
        for (XWPFRun run : p.getRuns()) {
            String text = run.getText(0);
            if (text == null || !text.contains("{{")) continue;
            for (Map.Entry<String, String> e : values.entrySet()) {
                text = text.replace(e.getKey(), e.getValue());
            }
            // POI không tự xuống dòng với "\n" (Word hiện như dấu cách) — tách dòng + addBreak()
            String[] lines = text.split("\\r?\\n", -1);
            run.setText(lines[0], 0);
            for (int i = 1; i < lines.length; i++) {
                run.addBreak();
                run.setText(lines[i]);
            }
        }
    }

    /** Mẫu ghi số lượng 2 chữ số ("01"). */
    private String formatQty(String qty) {
        try {
            int n = Integer.parseInt(qty.trim());
            return n < 10 ? String.format("%02d", n) : String.valueOf(n);
        } catch (Exception e) {
            return qty == null || qty.isBlank() ? "01" : qty;
        }
    }

    private String nvl(String value) {
        return (value == null || value.isBlank()) ? BLANK : value.trim();
    }
}

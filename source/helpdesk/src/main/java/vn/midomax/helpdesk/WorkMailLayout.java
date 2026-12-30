package vn.midomax.helpdesk;

import org.springframework.web.util.HtmlUtils;

/**
 * Khung mail HTML của phân hệ Theo dõi công việc (đầu - nội dung - nút - chân), cùng tông màu mail ticket
 * ({@code EmailService.buildEmailTemplate}). Mọi chữ người dùng nhập phải đi qua {@link #escape} —
 * {@link #page} và {@link #row} tự làm, riêng tham số contentHtml do nơi gọi chịu trách nhiệm.
 */
final class WorkMailLayout {

    private WorkMailLayout() {
    }

    /** UTF-8: chỉ escape ký tự của HTML, tiếng Việt giữ nguyên. */
    static String escape(String text) {
        return text == null ? "" : HtmlUtils.htmlEscape(text, "UTF-8");
    }

    /** Tiêu đề mail không được xuống dòng. */
    static String subject(String text) {
        return text == null ? "" : text.replaceAll("[\\r\\n\\u0085\\u2028\\u2029]+", " ").trim();
    }

    /** Một dòng "nhãn: giá trị" cho {@link #table}; giá trị trống thì bỏ cả dòng. */
    static String row(String label, String value) {
        if (value == null || value.isBlank()) return "";
        return "<tr style='border-bottom:1px solid #f1f5f9;'>"
                + "<td style='padding:12px 20px;color:#64748b;width:35%;font-weight:600;'>" + escape(label) + ":</td>"
                + "<td style='padding:12px 20px;color:#0f172a;font-weight:600;'>" + escape(value) + "</td></tr>";
    }

    static String table(String rows) {
        return "<table style='width:100%;border-collapse:collapse;font-size:14px;text-align:left;"
                + "border:1px solid #e2e8f0;'>" + rows + "</table>";
    }

    static String page(String header, String title, String contentHtml, String buttonLabel, String buttonUrl) {
        return "<!DOCTYPE html><html><head><meta charset='UTF-8'>"
                + "<meta name='viewport' content='width=device-width, initial-scale=1.0'></head>"
                + "<body style='font-family:\"Segoe UI\",Roboto,Helvetica,Arial,sans-serif;background-color:#f1f5f9;"
                + "margin:0;padding:30px 10px;color:#1e293b;'>"
                + "<div style='max-width:640px;margin:0 auto;background:#ffffff;border-radius:16px;overflow:hidden;"
                + "border:1px solid #e2e8f0;'>"
                + "<div style='background:#1e3a8a;background:linear-gradient(135deg,#1e3a8a 0%,#3b82f6 100%);"
                + "padding:30px;color:#ffffff;text-align:center;'>"
                + "<div style='font-size:13px;font-weight:700;letter-spacing:2px;color:#93c5fd;margin-bottom:8px;'>"
                + "THEO DÕI CÔNG VIỆC</div>"
                + "<h1 style='margin:0;font-size:24px;font-weight:800;'>MIDOMAX IT PORTAL</h1>"
                + "<div style='display:inline-block;padding:5px 16px;border-radius:20px;font-size:13px;font-weight:600;"
                + "margin-top:15px;border:1px solid #93c5fd;'>" + escape(header) + "</div></div>"
                + "<div style='padding:35px 35px 25px;'>"
                + "<h2 style='color:#0f172a;margin-top:0;font-size:20px;border-bottom:2px solid #f1f5f9;"
                + "padding-bottom:12px;'>" + escape(title) + "</h2>"
                + contentHtml
                + "<div style='text-align:center;margin:35px 0 15px;'>"
                + "<a href='" + escape(buttonUrl) + "' style='background:#2563eb;color:#ffffff;padding:14px 32px;"
                + "border-radius:10px;text-decoration:none;font-weight:700;font-size:15px;display:inline-block;'>"
                + escape(buttonLabel) + "</a></div></div>"
                + "<div style='background:#f8fafc;padding:25px 30px;text-align:center;border-top:1px solid #e2e8f0;"
                + "font-size:12px;color:#94a3b8;line-height:1.6;'>"
                + "Đây là email thông báo tự động từ Midomax IT Portal. Vui lòng không trả lời email này.</div>"
                + "</div></body></html>";
    }
}

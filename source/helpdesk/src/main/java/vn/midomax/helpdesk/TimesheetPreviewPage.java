package vn.midomax.helpdesk;

import org.springframework.web.util.HtmlUtils;

import java.time.YearMonth;

/** Trang XEM TRƯỚC mail bảng công của một người. Mọi giá trị lấy từ dữ liệu đều được escape. */
final class TimesheetPreviewPage {

    private TimesheetPreviewPage() {
    }

    static String notFound(String employeeCode) {
        return "<!DOCTYPE html><html><head><meta charset='UTF-8'></head><body>"
                + "<p style='font-family:sans-serif;'>Không tìm thấy bảng công của mã " + esc(employeeCode) + ".</p>"
                + "</body></html>";
    }

    static String render(AttendanceTimesheetController.TimesheetRow row, YearMonth ym, String mailHtml) {
        // Nhúng qua iframe srcdoc để nội dung mail giữ nguyên, không đụng CSS trang ngoài
        String srcdoc = mailHtml.replace("&", "&amp;").replace("\"", "&quot;");
        String email = row.isHasEmail() ? row.getEmail() : "(chưa có email)";
        // Tên đi qua data-name, KHÔNG nối vào chuỗi JavaScript của onsubmit
        String form = !row.isHasEmail() ? "" :
                "<form method='post' action='/attendance/timesheet/send-mail' style='margin:0 0 0 auto;'"
                + " data-name='" + esc(row.getFullName()) + "'"
                + " onsubmit=\"return confirm('Xác nhận gửi mail bảng công cho ' + this.dataset.name + '?')"
                + " &amp;&amp; (this.querySelector('button').disabled = true);\">"
                + "<input type='hidden' name='month' value='" + ym.getMonthValue() + "'>"
                + "<input type='hidden' name='year' value='" + ym.getYear() + "'>"
                + "<input type='hidden' name='employeeCode' value='" + esc(row.getEmployeeCode()) + "'>"
                + "<input type='hidden' name='userId' value='" + row.getUserId() + "'>"
                + "<button style='background:#15803d; color:#fff; border:none; padding:8px 18px;"
                + " border-radius:8px; font-weight:700; cursor:pointer;'>✉ Xác nhận gửi mail</button></form>";
        return "<!DOCTYPE html><html><head><meta charset='UTF-8'><title>Xem trước bảng công</title></head>"
                + "<body style='margin:0; font-family:Segoe UI,Arial,sans-serif;'>"
                + "<div style='position:sticky; top:0; background:#1e3a8a; color:#fff; padding:12px 20px;"
                + " display:flex; align-items:center; gap:14px; flex-wrap:wrap;'>"
                + "<b>XEM TRƯỚC</b> — bảng công tháng " + ym.getMonthValue() + "/" + ym.getYear()
                + " của " + esc(row.getFullName()) + " · sẽ gửi đến <b>" + esc(email) + "</b>"
                + form
                + "</div>"
                + "<iframe style='width:100%; height:calc(100vh - 58px); border:0; background:#fff;'"
                + " srcdoc=\"" + srcdoc + "\"></iframe>"
                + "</body></html>";
    }

    private static String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value, "UTF-8");
    }
}

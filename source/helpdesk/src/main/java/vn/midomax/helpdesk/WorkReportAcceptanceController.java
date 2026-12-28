package vn.midomax.helpdesk;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Người được giao bấm Nhận việc / Từ chối trong popup chi tiết. Từ chối phải có lý do; việc vẫn đứng tên họ
 * (nhãn "từ chối") tới khi người giao chuyển cho người khác. Lý do lưu thêm vào bình luận để giữ lịch sử.
 */
@RestController
public class WorkReportAcceptanceController {

    static final int MAX_REASON = 500;

    private final WorkReportService workReportService;
    private final EmailService emailService;
    private final AppUserRepository appUserRepository;

    public WorkReportAcceptanceController(WorkReportService workReportService, EmailService emailService,
                                          AppUserRepository appUserRepository) {
        this.workReportService = workReportService;
        this.emailService = emailService;
        this.appUserRepository = appUserRepository;
    }

    @PostMapping("/work-reports/api/{id}/respond")
    public Map<String, Object> respond(@PathVariable("id") Long id, @RequestParam("accept") boolean accept,
                                       @RequestParam(value = "reason", required = false, defaultValue = "") String reason,
                                       Authentication authentication) {
        String me = WorkReportController.currentHandle(authentication);
        WorkReport r = workReportService.getReportById(id);
        if (r == null || r.getAssignee() == null || !r.getAssignee().trim().equalsIgnoreCase(me)) {
            return error("Việc này không còn giao cho bạn.");
        }
        String state = r.getAcceptState();
        boolean pending = WorkReport.ACCEPT_PENDING.equals(state);
        // Đã từ chối mà đổi ý thì vẫn nhận lại được; đã nhận rồi thì không từ chối nữa.
        if (!pending && !(accept && WorkReport.ACCEPT_DECLINED.equals(state))) {
            return error("Việc này không còn chờ bạn nhận.");
        }
        String note = reason.trim();
        if (!accept && note.isEmpty()) return error("Hãy ghi lý do từ chối.");
        if (note.length() > MAX_REASON) return error("Lý do tối đa " + MAX_REASON + " ký tự.");

        r.setAcceptStatus(accept ? WorkReport.ACCEPT_ACCEPTED : WorkReport.ACCEPT_DECLINED);
        r.setDeclineReason(accept ? null : note);
        workReportService.saveReport(r);
        if (!accept) workReportService.addComment(id, me, "Từ chối nhận việc: " + note);
        tellAssigners(r, me, accept, note);
        return Map.of("status", "success");
    }

    /** Báo chuông người giao gần nhất và người tạo việc. */
    private void tellAssigners(WorkReport r, String me, boolean accept, String note) {
        Set<String> to = new LinkedHashSet<>();
        for (String h : new String[]{r.getAssignedBy(), r.getCreatedBy()}) {
            if (h != null && !h.isBlank() && !h.trim().equalsIgnoreCase(me)) to.add(h.trim().toLowerCase());
        }
        String who = WorkReportPeopleNames.of(appUserRepository.findAll()).name(me);
        String title = (accept ? "✅ " + who + " đã nhận việc: " : "⛔ " + who + " từ chối nhận việc: ") + r.getTaskTitle();
        if (title.length() > 250) title = title.substring(0, 249) + "…"; // cột title 255 ký tự
        String message = accept ? "Dự án " + r.getProjectName()
                : "Lý do: " + (note.length() > 150 ? note.substring(0, 150) + "…" : note);
        for (String h : to) {
            try {
                emailService.notifyBell(h, title, message, "REPORT", "/work-reports/open/" + r.getId());
            } catch (Exception ignored) {
                // Chuông lỗi không làm hỏng việc nhận / từ chối
            }
        }
    }

    private static Map<String, Object> error(String message) {
        return Map.of("status", "error", "message", message);
    }
}

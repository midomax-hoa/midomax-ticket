package vn.midomax.helpdesk;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;

/** Lưu ghi chép daily từ tab Daily. Mọi luật và quyền nằm ở WorkDailyNoteService. */
@Controller
@RequestMapping("/work-reports/projects")
public class WorkDailyNoteController {

    private final WorkDailyNoteService notes;
    private final WorkProjectNotices notices;

    public WorkDailyNoteController(WorkDailyNoteService notes, WorkProjectNotices notices) {
        this.notes = notes;
        this.notices = notices;
    }

    @PostMapping("/{id}/daily")
    public String save(@PathVariable("id") Long id, @RequestParam Map<String, String> form,
                       Authentication auth, RedirectAttributes redirect) {
        String me = WorkReportController.currentHandle(auth);
        try {
            WorkDailyNoteService.Saved saved = notes.save(id, new WorkDailyNoteService.Form(
                    dayOf(form.get("date")), form.get("done"), form.get("plan"), form.get("blocker")), me);
            // Chuông gửi sau khi đã lưu xong, lỗi chuông không làm mất ghi chép
            if (saved.newlyBlocked()) notices.blocked(saved.project(), saved.note(), me);
            redirect.addFlashAttribute("successMessage", "Đã lưu ghi chép daily hôm nay.");
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
            redirect.addFlashAttribute("dailyForm", new HashMap<>(form));
        }
        return "redirect:/work-reports/projects/" + id + "?tab=daily";
    }

    /** Ngày thiếu hoặc sai → null, service từ chối như ngày khác hôm nay. */
    private static LocalDate dayOf(String raw) {
        try {
            return raw == null ? null : LocalDate.parse(raw);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}

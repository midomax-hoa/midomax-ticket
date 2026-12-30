package vn.midomax.helpdesk;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Đặt, sửa, huỷ lịch họp ở tab Lịch họp; mở một cuộc họp từ mail / chuông. Quyền nằm ở WorkMeetingService. */
@Controller
@RequestMapping("/work-reports")
public class WorkMeetingController {

    private final WorkMeetingService meetings;
    private final WorkMeetingNotices notices;

    public WorkMeetingController(WorkMeetingService meetings, WorkMeetingNotices notices) {
        this.meetings = meetings;
        this.notices = notices;
    }

    @PostMapping("/projects/{id}/meetings")
    public String create(@PathVariable("id") Long id, @RequestParam Map<String, String> form,
                         Authentication auth, RedirectAttributes redirect) {
        return save(id, "new", form, redirect, () -> {
            WorkMeeting m = meetings.create(id, formOf(form), me(auth));
            notices.invited(m, me(auth));
            return "Đã đặt lịch \"" + m.getTitle() + "\" và báo cho mọi thành viên dự án.";
        });
    }

    @PostMapping("/projects/{id}/meetings/{meetingId}/update")
    public String update(@PathVariable("id") Long id, @PathVariable("meetingId") Long meetingId,
                         @RequestParam Map<String, String> form, Authentication auth, RedirectAttributes redirect) {
        return save(id, meetingId.toString(), form, redirect, () -> {
            WorkMeetingService.Saved saved = meetings.update(id, meetingId, number(form.get("version")), formOf(form), me(auth));
            if (!saved.rescheduled()) return "Đã lưu. Giờ và nơi họp không đổi nên không báo lại cho mọi người.";
            notices.rescheduled(saved.meeting(), me(auth));
            return "Đã đổi lịch \"" + saved.meeting().getTitle() + "\" và báo cho mọi thành viên dự án.";
        });
    }

    @PostMapping("/projects/{id}/meetings/{meetingId}/cancel")
    public String cancel(@PathVariable("id") Long id, @PathVariable("meetingId") Long meetingId,
                         Authentication auth, RedirectAttributes redirect) {
        return run(id, redirect, () -> {
            WorkMeeting m = meetings.cancel(id, meetingId, me(auth));
            notices.cancelled(m, me(auth));
            return "Đã huỷ \"" + m.getTitle() + "\" và báo cho mọi thành viên dự án.";
        });
    }

    /** Link trong mail và chuông: mở tab Lịch ở buổi tới (đã họp xong thì buổi cuối) kèm khung chi tiết. */
    @GetMapping("/meetings/{meetingId}")
    public String open(@PathVariable("meetingId") Long meetingId, Authentication auth, RedirectAttributes redirect) {
        WorkMeeting m = meetings.findVisible(meetingId, me(auth));
        String problem = null;
        LocalDateTime at = null;
        if (m == null) {
            problem = "Cuộc họp không còn tồn tại hoặc bạn không ở trong dự án của cuộc họp này.";
        } else if (m.isCancelled()) {
            problem = "Cuộc họp \"" + m.getTitle() + "\" đã bị huỷ.";
        } else {
            LocalDateTime now = LocalDateTime.now();
            List<LocalDateTime> all = WorkMeetingOccurrences.all(m);
            at = WorkMeetingOccurrences.next(m, now);
            if (at == null) at = all.get(all.size() - 1);
            if (!WorkMeetingCalendarModel.shows(at)) problem = "Cuộc họp \"" + m.getTitle() + "\" đã diễn ra xong từ ngày " + WorkMeetingText.date(at) + ".";
        }
        if (problem != null) {
            redirect.addFlashAttribute("openTaskError", problem);
            return "redirect:/work-reports?view=calendar";
        }
        return "redirect:/work-reports?view=calendar&meeting=" + WorkMeetingCalendarModel.eventKey(m, at);
    }

    /** Lưu lỗi thì meetingForm (flash) giữ những gì đã gõ và cho biết hộp thoại nào phải mở lại. */
    private static String save(Long id, String key, Map<String, String> form, RedirectAttributes redirect, Supplier<String> action) {
        String view = run(id, redirect, action);
        if (redirect.getFlashAttributes().containsKey("errorMessage")) {
            Map<String, String> typed = new HashMap<>(form);
            typed.put("key", key);
            redirect.addFlashAttribute("meetingForm", typed);
        }
        return view;
    }

    private static String run(Long id, RedirectAttributes redirect, Supplier<String> action) {
        try {
            redirect.addFlashAttribute("successMessage", action.get());
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/work-reports/projects/" + id + "?tab=meetings";
    }

    private static WorkMeetingService.Form formOf(Map<String, String> f) {
        LocalDate day = WorkProjectController.date(f.get("date"));
        LocalTime time = time(f.get("time"));
        return new WorkMeetingService.Form(WorkMeeting.Type.of(f.get("type")), f.get("title"),
                day == null || time == null ? null : day.atTime(time), number(f.get("duration")),
                WorkMeeting.Repeat.of(f.get("repeat")), WorkProjectController.date(f.get("repeatUntil")),
                f.get("location"), f.get("agenda"), number(f.get("remind")), id(f.get("sprintId")));
    }

    private static LocalTime time(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalTime.parse(raw.trim()).withSecond(0).withNano(0);
        } catch (DateTimeParseException e) {
            throw new IllegalStateException("Giờ họp \"" + raw + "\" không hợp lệ. Hãy ghi như 09:00.");
        }
    }

    private static Integer number(String raw) {
        Long n = id(raw);
        return n == null ? null : (int) Math.min(n, Integer.MAX_VALUE);
    }

    private static Long id(String raw) {
        if (raw == null || raw.isBlank()) return null;
        if (!raw.trim().matches("\\d{1,18}")) throw new IllegalStateException("Lựa chọn \"" + raw + "\" không hợp lệ. Hãy tải lại trang và chọn lại.");
        return Long.valueOf(raw.trim());
    }

    private static String me(Authentication auth) {
        return WorkReportController.currentHandle(auth);
    }
}

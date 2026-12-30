package vn.midomax.helpdesk;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Ghi dữ liệu sprint. Form ở tab Sprint thì quay lại tab kèm thông báo; /task-sprint trả JSON cho popup chi tiết và
 * tab Backlog. Mọi luật và quyền nằm ở WorkSprintService.
 */
@Controller
@RequestMapping("/work-reports")
public class WorkSprintController {

    private final WorkSprintService sprints;
    private final WorkSprintNotesService notes;

    public WorkSprintController(WorkSprintService sprints, WorkSprintNotesService notes) {
        this.sprints = sprints;
        this.notes = notes;
    }

    /** Biên bản cuối sprint. Lưu lỗi thì sprintNotesForm (flash) giữ chữ đã gõ và hộp thoại mở lại. */
    @PostMapping("/projects/{id}/sprints/{sprintId}/notes")
    public String notes(@PathVariable("id") Long id, @PathVariable("sprintId") Long sprintId,
                        @RequestParam(name = "version", required = false) Integer version,
                        @RequestParam Map<String, String> form, Authentication auth, RedirectAttributes redirect) {
        String view = run(id, redirect, () -> {
            WorkSprint s = notes.save(id, sprintId, version, new WorkSprintNotesService.Form(form.get("reviewNote"),
                    form.get("retroGood"), form.get("retroImprove"), form.get("retroActions")), me(auth));
            return (s.getNotesAt() == null ? "Đã xoá biên bản của \"" : "Đã lưu biên bản của \"") + s.getName() + "\".";
        });
        if (redirect.getFlashAttributes().containsKey("errorMessage")) {
            Map<String, String> typed = new HashMap<>(form);
            typed.put("key", sprintId.toString());
            redirect.addFlashAttribute("sprintNotesForm", typed);
        }
        return view;
    }

    @PostMapping("/projects/{id}/sprints")
    public String create(@PathVariable("id") Long id, @RequestParam Map<String, String> form,
                         Authentication auth, RedirectAttributes redirect) {
        return save(id, "new", form, redirect,
                () -> "Đã lập \"" + sprints.create(id, formOf(form), me(auth)).getName() + "\". Hãy chọn việc đưa vào sprint ở bên dưới.");
    }

    @PostMapping("/projects/{id}/sprints/{sprintId}/update")
    public String update(@PathVariable("id") Long id, @PathVariable("sprintId") Long sprintId,
                         @RequestParam Map<String, String> form, Authentication auth, RedirectAttributes redirect) {
        return save(id, sprintId.toString(), form, redirect,
                () -> "Đã lưu \"" + sprints.update(id, sprintId, formOf(form), me(auth)).getName() + "\".");
    }

    @PostMapping("/projects/{id}/sprints/{sprintId}/start")
    public String start(@PathVariable("id") Long id, @PathVariable("sprintId") Long sprintId,
                        Authentication auth, RedirectAttributes redirect) {
        return run(id, redirect, () -> "\"" + sprints.start(id, sprintId, me(auth)).getName() + "\" đã bắt đầu.");
    }

    /** moveTo: BACKLOG, NONE hoặc id của sprint chưa bắt đầu. */
    @PostMapping("/projects/{id}/sprints/{sprintId}/close")
    public String close(@PathVariable("id") Long id, @PathVariable("sprintId") Long sprintId,
                        @RequestParam(name = "moveTo", required = false) String moveTo,
                        Authentication auth, RedirectAttributes redirect) {
        return run(id, redirect, () -> {
            int moved = sprints.close(id, sprintId, moveTo, me(auth));
            return "Đã đóng sprint." + (moved > 0 ? " Đã chuyển " + moved + " việc chưa xong." : "");
        });
    }

    @PostMapping("/projects/{id}/sprints/{sprintId}/delete")
    public String delete(@PathVariable("id") Long id, @PathVariable("sprintId") Long sprintId,
                         Authentication auth, RedirectAttributes redirect) {
        return run(id, redirect, () -> {
            sprints.delete(id, sprintId, me(auth));
            return "Đã xoá sprint. Công việc bên trong vẫn còn, chuyển về phần chưa xếp sprint.";
        });
    }

    /** Đưa nhiều việc đã tick vào sprint đang chọn. */
    @PostMapping("/projects/{id}/sprint-tasks")
    public String addTasks(@PathVariable("id") Long id, @RequestParam("sprintId") Long sprintId,
                           @RequestParam(name = "task", required = false) List<Long> tasks,
                           Authentication auth, RedirectAttributes redirect) {
        return run(id, redirect, () -> "Đã đưa " + sprints.addTasks(sprintId, tasks, me(auth)) + " việc vào sprint.");
    }

    @PostMapping("/projects/{id}/sprint-tasks/remove")
    public String removeTask(@PathVariable("id") Long id, @RequestParam("task") Long task,
                             Authentication auth, RedirectAttributes redirect) {
        return run(id, redirect, () -> {
            sprints.removeTask(task, me(auth));
            return "Đã bỏ việc ra khỏi sprint.";
        });
    }

    /** Đổi sprint của một việc; sprintId trống = bỏ khỏi sprint. */
    @PostMapping("/task-sprint")
    @ResponseBody
    public ResponseEntity<Map<String, String>> taskSprint(@RequestParam("id") Long id,
                                                          @RequestParam(name = "sprintId", required = false) Long sprintId,
                                                          Authentication auth) {
        try {
            if (sprintId == null) sprints.removeTask(id, me(auth));
            else sprints.addTasks(sprintId, List.of(id), me(auth));
            return ResponseEntity.ok(Map.of("status", "success"));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("status", "error", "message", e.getMessage()));
        }
    }

    /** Lưu lỗi thì sprintForm (flash) giữ những gì đã gõ và cho biết hộp thoại nào phải mở lại. */
    private static String save(Long id, String key, Map<String, String> form, RedirectAttributes redirect, Supplier<String> action) {
        String view = run(id, redirect, action);
        if (redirect.getFlashAttributes().containsKey("errorMessage")) {
            Map<String, String> typed = new HashMap<>(form);
            typed.put("key", key);
            redirect.addFlashAttribute("sprintForm", typed);
        }
        return view;
    }

    private static String run(Long id, RedirectAttributes redirect, Supplier<String> action) {
        try {
            redirect.addFlashAttribute("successMessage", action.get());
        } catch (IllegalStateException e) {
            redirect.addFlashAttribute("errorMessage", e.getMessage());
        }
        return "redirect:/work-reports/projects/" + id + "?tab=sprint";
    }

    private static WorkSprintService.Form formOf(Map<String, String> form) {
        return new WorkSprintService.Form(form.get("name"), form.get("goal"),
                WorkProjectController.date(form.get("startDate")), WorkProjectController.date(form.get("endDate")));
    }

    private static String me(Authentication auth) {
        return WorkReportController.currentHandle(auth);
    }
}

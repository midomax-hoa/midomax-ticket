package vn.midomax.helpdesk;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.DateTimeException;
import java.time.YearMonth;

/** Trang bảng công hỏi định kỳ. URL dưới /attendance nên ăn quyền phân hệ HR như chính trang đó. */
@RestController
public class TimesheetMailStatusController {

    private final TimesheetMailProgress progress;

    public TimesheetMailStatusController(TimesheetMailProgress progress) {
        this.progress = progress;
    }

    @GetMapping("/attendance/timesheet/mail-status")
    public ResponseEntity<TimesheetMailProgress.Summary> status(
            @RequestParam int month, @RequestParam int year) {
        try {
            return ResponseEntity.ok(progress.of(YearMonth.of(year, month)));
        } catch (DateTimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }
}

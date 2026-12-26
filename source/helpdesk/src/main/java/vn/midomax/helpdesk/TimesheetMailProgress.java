package vn.midomax.helpdesk;

import org.springframework.stereotype.Component;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Tình hình gửi mail bảng công của một tháng, cho trang bảng công và lượt hỏi lại định kỳ. */
@Component
public class TimesheetMailProgress {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM");

    private final TimesheetMailStatusRepository repository;
    private final TimesheetMailWorker worker;

    public TimesheetMailProgress(TimesheetMailStatusRepository repository, TimesheetMailWorker worker) {
        this.repository = repository;
        this.worker = worker;
    }

    /** Một người: không kèm email hay tên (riêng error là nguyên văn lỗi Microsoft trả về, chỉ HR xem được). */
    public record Row(Long userId, String status, String label, String badge, String time, String error) { }

    public record Summary(long pending, long sent, long failed, List<Row> rows) {
        public Map<Long, Row> byUser() {
            return rows.stream().collect(Collectors.toMap(Row::userId, r -> r));
        }
    }

    public Summary of(YearMonth month) {
        List<Row> rows = repository.findByPeriod(month.toString()).stream().map(this::row).toList();
        long sent = rows.stream().filter(r -> r.status().equals("SENT")).count();
        long failed = rows.stream().filter(r -> r.status().equals("FAILED")).count();
        return new Summary(rows.size() - sent - failed, sent, failed, rows);
    }

    private Row row(TimesheetMailStatus s) {
        if (s.isInProgress() && !worker.isInProgress(s)) {
            return new Row(s.getUserId(), "FAILED", "Lỗi", "b-no", null, TimesheetMailWorker.lostReason(s));
        }
        String label = switch (s.getStatus()) {
            case QUEUED -> "Chờ gửi";
            case SENDING -> "Đang gửi";
            case SENT -> "Đã gửi";
            case FAILED -> "Lỗi";
        };
        String badge = switch (s.getStatus()) {
            case QUEUED, SENDING -> "b-pending";
            case SENT -> "b-ok";
            case FAILED -> "b-no";
        };
        String time = s.getSentAt() == null ? null : s.getSentAt().format(TIME);
        return new Row(s.getUserId(), s.getStatus().name(), label, badge, time, s.getError());
    }
}

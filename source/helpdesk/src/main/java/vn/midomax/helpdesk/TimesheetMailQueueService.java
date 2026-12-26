package vn.midomax.helpdesk;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Xếp mail bảng công vào hàng đợi: quyết định ai cần gửi, ghi trạng thái QUEUED rồi
 * mới giao cho worker.
 */
@Service
public class TimesheetMailQueueService {

    private final TimesheetMailStatusRepository repository;
    private final TimesheetMailService mailService;
    private final TimesheetMailWorker worker;

    public TimesheetMailQueueService(TimesheetMailStatusRepository repository,
                                     TimesheetMailService mailService,
                                     TimesheetMailWorker worker) {
        this.repository = repository;
        this.mailService = mailService;
        this.worker = worker;
    }

    /** Kết quả một lần bấm gửi. */
    public record Result(YearMonth month, int queued, int alreadySent, int inProgress, int noEmail) {

        public String message() {
            String label = month.getMonthValue() + "/" + month.getYear();
            StringBuilder msg = new StringBuilder(queued > 0
                    ? "Đang gửi nền bảng công tháng " + label + " cho " + queued + " nhân viên."
                    : "Không có mail nào cần gửi cho bảng công tháng " + label + ".");
            if (alreadySent > 0) msg.append(" ").append(alreadySent).append(" người đã nhận đúng bảng này nên bỏ qua.");
            if (inProgress > 0) msg.append(" ").append(inProgress).append(" người đang được gửi từ lần bấm trước.");
            if (noEmail > 0) msg.append(" ").append(noEmail).append(" người chưa có email.");
            return msg.toString();
        }
    }

    /**
     * synchronized: bấm đúp hay hai người bấm cùng lúc thì lượt sau phải thấy dòng QUEUED của lượt trước
     * (app chạy một instance, khoá unique là chốt chặn cuối). Không đặt @Transactional ở đây: saveAll
     * phải commit xong trước khi worker nhận việc và trước khi nhả khoá.
     *
     * @param single gửi riêng một người: luôn gửi lại, kể cả đã nhận đúng bảng này
     * @throws DataIntegrityViolationException nếu nơi khác vừa tạo cùng dòng trạng thái
     */
    public synchronized Result enqueue(List<AttendanceTimesheetController.TimesheetRow> rows, YearMonth month,
                                       boolean single, String requestedBy, String senderEmail) {
        Map<Long, TimesheetMailStatus> existing = repository.findByPeriod(month.toString()).stream()
                .collect(Collectors.toMap(TimesheetMailStatus::getUserId, Function.identity()));
        String subject = mailService.subject(month);

        List<TimesheetMailStatus> toSave = new ArrayList<>();
        List<String> bodies = new ArrayList<>();
        int alreadySent = 0, inProgress = 0, noEmail = 0;
        for (AttendanceTimesheetController.TimesheetRow row : rows) {
            if (!row.isHasEmail()) {
                noEmail++;
                continue;
            }
            TimesheetMailStatus status = existing.get(row.getUserId());
            if (status != null && worker.isInProgress(status)) {
                inProgress++;
                continue;
            }
            String email = row.getEmail().trim();
            String html = mailService.html(row, month);
            String hash = sha256(html);
            if (!single && status != null && status.getStatus() == TimesheetMailStatus.Status.SENT
                    && email.equalsIgnoreCase(status.getEmail()) && hash.equals(status.getContentHash())) {
                alreadySent++;
                continue;
            }
            if (status == null) status = new TimesheetMailStatus(month.toString(), row.getUserId());
            status.queue(email, hash, requestedBy, senderEmail);
            toSave.add(status);
            bodies.add(html);
        }

        if (!toSave.isEmpty()) {
            List<TimesheetMailStatus> saved = repository.saveAll(toSave);
            List<TimesheetMailWorker.Mail> mails = new ArrayList<>();
            for (int i = 0; i < saved.size(); i++) {
                TimesheetMailStatus s = saved.get(i);
                mails.add(new TimesheetMailWorker.Mail(s.getId(), s.getSenderEmail(), s.getEmail(), subject, bodies.get(i)));
            }
            worker.start(mails, single);
        }
        return new Result(month, toSave.size(), alreadySent, inProgress, noEmail);
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // JVM nào cũng có SHA-256
        }
    }
}

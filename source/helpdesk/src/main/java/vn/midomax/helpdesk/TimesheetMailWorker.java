package vn.midomax.helpdesk;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Gửi lần lượt một đợt mail bảng công ở làn nền và ghi trạng thái từng người. */
@Component
public class TimesheetMailWorker implements SmartInitializingSingleton {

    static final String LOST_QUEUED = "Bị gián đoạn trước khi gửi, hãy bấm gửi lại";
    static final String LOST_SENDING = "Bị gián đoạn lúc đang gửi, có thể đã gửi rồi";

    private static final Logger log = LoggerFactory.getLogger(TimesheetMailWorker.class);

    /** Bản chụp đủ để gửi, không mang theo entity của request. */
    record Mail(Long statusId, String sender, String to, String subject, String html) { }

    private final TimesheetMailStatusRepository repository;
    private final GraphEmailService graphEmailService;
    private final MailDispatcher dispatcher;
    /** Exchange Online giới hạn mỗi mailbox khoảng 30 mail/phút. */
    private final long delayMs;
    /** Dòng trạng thái worker đang giữ thật sự, để nhận ra dòng kẹt do mất kết nối DB lúc ghi trạng thái. */
    private final Set<Long> held = ConcurrentHashMap.newKeySet();

    public TimesheetMailWorker(TimesheetMailStatusRepository repository,
                               GraphEmailService graphEmailService,
                               MailDispatcher dispatcher,
                               @Value("${app.mail.timesheet-delay-ms:2000}") long delayMs) {
        this.repository = repository;
        this.graphEmailService = graphEmailService;
        this.dispatcher = dispatcher;
        this.delayMs = delayMs;
    }

    /** @param single gửi riêng một người: đi làn mail lẻ, không phải chờ đợt hàng loạt đang chạy */
    void start(List<Mail> mails, boolean single) {
        List<Long> ids = mails.stream().map(Mail::statusId).toList();
        held.addAll(ids);
        String description = mails.size() + " mail bảng công";
        Runnable run = () -> {
            try {
                run(mails);
            } finally {
                ids.forEach(held::remove);
            }
        };
        if (!(single ? dispatcher.submitTicketMail(description, run) : dispatcher.submitBulk(description, run))) {
            ids.forEach(held::remove);
            ids.forEach(id -> update(id, s -> s.failed(LOST_QUEUED)));
        }
    }

    /** Đang chờ hoặc đang gửi thật. Ghi QUEUED/SENDING mà worker không giữ là dòng kẹt, phải cho gửi lại. */
    boolean isInProgress(TimesheetMailStatus status) {
        return status.isInProgress() && held.contains(status.getId());
    }

    static String lostReason(TimesheetMailStatus status) {
        return status.getStatus() == TimesheetMailStatus.Status.QUEUED ? LOST_QUEUED : LOST_SENDING;
    }

    private void run(List<Mail> mails) {
        for (int i = 0; i < mails.size(); i++) {
            if (i > 0 && !dispatcher.pauseBulk(delayMs)) return;
            if (dispatcher.isStopping()) return;
            send(mails.get(i));
            held.remove(mails.get(i).statusId());
        }
    }

    private void send(Mail mail) {
        // Không ghi được SENDING thì chưa gửi: thà báo lỗi còn hơn gửi mà không có dấu vết
        if (!update(mail.statusId(), TimesheetMailStatus::sending)) {
            update(mail.statusId(), s -> s.failed("Không ghi được trạng thái, chưa gửi"));
            return;
        }
        try {
            graphEmailService.sendEmailFrom(mail.sender(), mail.to(), mail.subject(), mail.html());
        } catch (Throwable e) { // kể cả Error của thư viện Graph: không được làm dừng cả đợt
            update(mail.statusId(), s -> s.failed(String.valueOf(e.getMessage())));
            return;
        }
        update(mail.statusId(), TimesheetMailStatus::sent);
    }

    private boolean update(Long id, Consumer<TimesheetMailStatus> change) {
        try {
            repository.findById(id).ifPresent(status -> {
                change.accept(status);
                repository.save(status);
            });
            return true;
        } catch (Exception e) {
            log.error("[TIMESHEET MAIL] Không cập nhật được trạng thái #{}: {}", id, e.getMessage(), e);
            return false;
        }
    }

    /** Chạy trước khi web server nhận request: dòng còn dang dở là của lần chạy trước, không ai gửi nốt. */
    @Override
    public void afterSingletonsInstantiated() {
        failInterrupted();
    }

    void failInterrupted() {
        List<TimesheetMailStatus> stuck = repository.findByStatusIn(
                List.of(TimesheetMailStatus.Status.QUEUED, TimesheetMailStatus.Status.SENDING));
        stuck.forEach(s -> s.failed(lostReason(s)));
        repository.saveAll(stuck);
    }
}

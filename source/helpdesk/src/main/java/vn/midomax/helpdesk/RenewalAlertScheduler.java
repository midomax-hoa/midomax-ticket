package vn.midomax.helpdesk;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Nhắc người phụ trách khi khoản gia hạn tới hạn. CHỈ gửi chuông trong app —
 * KHÔNG tạo ticket tự động (quyết định của nghiệp vụ: vài chục khoản gia hạn mà
 * sinh ticket mỗi lần sẽ làm loãng hàng đợi ticket thật).
 *
 * Mốc nhắc: alertDays của từng khoản (mặc định 30), 7, và 1 ngày trước hạn.
 * Đã quá hạn thì nhắc lại mỗi 7 ngày, không nhắc mỗi sáng.
 */
@Component
public class RenewalAlertScheduler {

    private static final DateTimeFormatter D_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int OVERDUE_REPEAT_DAYS = 7;

    private final SoftwareLicenseRepository repo;
    private final EmailService emailService;

    public RenewalAlertScheduler(SoftwareLicenseRepository repo, EmailService emailService) {
        this.repo = repo;
        this.emailService = emailService;
    }

    /** 8h sáng hằng ngày. */
    @Scheduled(cron = "0 0 8 * * *")
    public void notifyUpcomingRenewals() {
        try {
            LocalDate today = LocalDate.now();
            List<SoftwareLicense> rows = repo.findByActiveTrueAndExpiryDateIsNotNull();

            for (SoftwareLicense r : rows) {
                // Một khoản lỗi không được làm chết cả vòng lặp — các khoản còn lại
                // vẫn phải được nhắc.
                try {
                    processOne(r, today);
                } catch (Exception e) {
                    System.err.println("[RENEWAL ALERT] Lỗi khi xử lý khoản id=" + r.getId()
                            + " (" + r.getName() + "): " + e.getMessage());
                }
            }
        } catch (Exception e) {
            System.err.println("[RENEWAL ALERT SCHEDULER ERROR] " + e.getMessage());
        }
    }

    private void processOne(SoftwareLicense r, LocalDate today) {
        String owner = r.getOwnerUsername();
        if (owner == null || owner.isBlank()) {
            // Không có người phụ trách thì không ai nhận chuông. Ghi log để IT thấy;
            // trang /renewals có ô đếm "Chưa gán phụ trách" cho việc rà soát.
            System.err.println("[RENEWAL ALERT] Khoản id=" + r.getId() + " '" + r.getName()
                    + "' chưa gán người phụ trách, bỏ qua.");
            return;
        }

        long daysLeft = ChronoUnit.DAYS.between(today, r.getExpiryDate());
        LocalDate lastAlert = r.getLastAlertDate();

        if (daysLeft < 0) {
            boolean dueAgain = lastAlert == null
                    || !lastAlert.isAfter(today.minusDays(OVERDUE_REPEAT_DAYS));
            if (dueAgain) {
                sendBell(r, owner,
                        "ĐÃ QUÁ HẠN: " + r.getName(),
                        r.getName() + " đã hết hạn từ ngày " + r.getExpiryDate().format(D_FMT)
                                + " (" + (-daysLeft) + " ngày trước). Cần gia hạn hoặc ngừng theo dõi.");
                markAlerted(r, today);
            }
            return;
        }

        // So khớp đúng mốc thay vì "<= mốc": dùng <= sẽ bắn chuông mỗi ngày kể từ mốc
        // đầu tiên. Đổi lại, nếu app không chạy đúng ngày trùng mốc thì trượt mốc đó —
        // chấp nhận được vì còn hai mốc sau (7 và 1 ngày).
        if (isAlertMilestone(daysLeft, r.getAlertDays()) && !today.equals(lastAlert)) {
            String when = daysLeft == 0 ? "hôm nay" : "còn " + daysLeft + " ngày";
            String money = r.getCostAmount() > 0
                    ? " Chi phí gia hạn dự kiến: " + String.format("%,d", r.getCostAmount()) + " đ."
                    : "";
            sendBell(r, owner,
                    "Sắp hết hạn: " + r.getName(),
                    r.getName() + " (" + r.getTypeLabel() + ") hết hạn ngày "
                            + r.getExpiryDate().format(D_FMT) + ", " + when + "." + money);
            markAlerted(r, today);
        }
    }

    private boolean isAlertMilestone(long daysLeft, int alertDays) {
        return daysLeft == alertDays || daysLeft == 7 || daysLeft == 1 || daysLeft == 0;
    }

    private void sendBell(SoftwareLicense r, String owner, String title, String message) {
        emailService.notifyBell(owner, title, message, "RENEWAL_ALERT", "/renewals?type=" + r.getType());
    }

    /** Ghi mốc đã nhắc để không bắn lại cùng một mốc; chỉ lưu khi thực sự có gửi. */
    private void markAlerted(SoftwareLicense r, LocalDate today) {
        r.setLastAlertDate(today);
        repo.save(r);
    }
}

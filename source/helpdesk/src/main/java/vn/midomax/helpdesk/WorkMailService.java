package vn.midomax.helpdesk;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Mail của phân hệ Theo dõi công việc. Nội dung dựng xong ngay trên thread của request (không mang entity sang
 * thread khác) rồi gửi ở nền. Không hàm nào ném lỗi ra ngoài: mail hỏng không được làm hỏng việc lưu.
 */
@Service
public class WorkMailService {

    private static final Logger log = LoggerFactory.getLogger(WorkMailService.class);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Value("${app.work-mail.enabled:true}")
    private boolean enabled;

    @Value("${app.mail.timesheet-delay-ms:2000}")
    private long bulkDelayMs;

    @Value("${app.base-url:https://ticket.midomax.vn}")
    private String baseUrl;

    @Autowired
    private EmailService emailService;

    @Autowired
    private MailDispatcher mailDispatcher;

    @Autowired
    private GraphEmailService graphEmailService;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private WorkReportRepository workReportRepository;

    /** Công việc (cha hoặc con) vừa được giao cho người phụ trách của nó; tự giao cho mình thì không gửi. */
    public void taskAssigned(WorkReport report, String actor) {
        if (report == null || skip(report.getAssignee(), actor)) return;
        try {
            String parentTitle = report.getParentId() == null ? null : workReportRepository
                    .findById(report.getParentId()).map(WorkReport::getTaskTitle).orElse(null);
            assignment(report.getAssignee(), actor, report.getTaskTitle(), report.getProjectName(),
                    report.getDueDate() == null ? "Chưa đặt" : report.getDueDate().format(DATE_TIME),
                    priorityLabel(report.getPriority()), parentTitle, report.getId());
        } catch (Exception e) {
            log.error("[MAIL] Không dựng được mail giao việc #{}: {}", report.getId(), e.getMessage(), e);
        }
    }

    /** Một dòng checklist vừa được giao cho người khác; nút mở công việc chứa dòng đó. */
    public void checklistAssigned(WorkReport parent, String title, String assignee, String actor) {
        if (parent == null || skip(assignee, actor)) return;
        try {
            assignment(assignee, actor, title, parent.getProjectName(), null, null,
                    parent.getTaskTitle(), parent.getId());
        } catch (Exception e) {
            log.error("[MAIL] Không dựng được mail giao việc con của #{}: {}", parent.getId(), e.getMessage(), e);
        }
    }

    private boolean skip(String assignee, String actor) {
        if (!enabled) return true;
        String to = WorkReportPeopleNames.handleOf(assignee);
        return to.isEmpty() || to.equals(WorkReportPeopleNames.handleOf(actor));
    }

    /** deadline / priority null = dòng checklist không có hai mục này. */
    private void assignment(String assignee, String actor, String title, String project, String deadline,
                            String priority, String parentTitle, Long reportId) {
        String giver = WorkReportPeopleNames.of(appUserRepository.findAll()).name(actor);
        String rows = WorkMailLayout.row("Dự án", project)
                + WorkMailLayout.row("Người giao", giver)
                + WorkMailLayout.row("Hạn chót", deadline)
                + WorkMailLayout.row("Ưu tiên", priority)
                + WorkMailLayout.row("Việc cha", parentTitle);
        send(assignee, "[Công việc] Bạn được giao: " + title,
                WorkMailLayout.page("BẠN ĐƯỢC GIAO VIỆC MỚI", title, WorkMailLayout.table(rows),
                        "Mở công việc", url("/work-reports/open/" + reportId)));
    }

    /** Địa chỉ đầy đủ cho link trong mail. */
    public String url(String path) {
        return baseUrl + path;
    }

    /**
     * Gửi một mail cho một người (tài khoản hoặc email). Tắt cờ hoặc không ra địa chỉ thì bỏ qua.
     * htmlBody dựng bằng {@link WorkMailLayout}.
     */
    public void send(String who, String subject, String htmlBody) {
        if (!enabled) return;
        try {
            String to = addressOf(who);
            if (to == null) return;
            String line = WorkMailLayout.subject(subject);
            mailDispatcher.submitTicketMail(to + " | " + line,
                    () -> graphEmailService.sendEmail(to, line, htmlBody));
        } catch (Exception e) {
            log.error("[MAIL] Không xếp được mail công việc cho {}: {}", who, e.getMessage(), e);
        }
    }

    /**
     * Cùng một nội dung cho nhiều người, mỗi người một mail riêng (không lộ danh sách), đi làn hàng loạt để không chặn
     * mail ticket. ics null = không đính kèm. expiresAt: quá giờ này mà chưa tới lượt gửi thì bỏ; null = lúc nào cũng gửi.
     */
    public void sendBulk(Collection<String> people, String subject, String htmlBody, byte[] ics, LocalDateTime expiresAt) {
        toEach(people, subject, htmlBody, ics, expiresAt, false);
    }

    /**
     * Như trên nhưng đi làn mail ticket, không nghỉ giữa hai mail: cho mail ít người mà gấp (nhắc họp), kẻo phải chờ sau
     * cả đợt gửi bảng công.
     */
    public void sendUrgent(Collection<String> people, String subject, String htmlBody, LocalDateTime expiresAt) {
        toEach(people, subject, htmlBody, null, expiresAt, true);
    }

    private void toEach(Collection<String> people, String subject, String htmlBody, byte[] ics, LocalDateTime expiresAt, boolean urgent) {
        if (!enabled) return;
        try {
            String line = WorkMailLayout.subject(subject);
            List<AppUserRepository.NameAndEmail> accounts = appUserRepository.findAllNamesAndEmails();
            for (String who : people) {
                String to = addressOf(who, accounts);
                if (to == null) continue;
                Runnable mail = () -> {
                    if (expiresAt != null && !LocalDateTime.now().isBefore(expiresAt)) {
                        log.warn("[MAIL] Bỏ mail quá giờ, chưa kịp gửi cho {}: {}", to, line);
                        return;
                    }
                    if (ics == null) graphEmailService.sendEmail(to, line, htmlBody);
                    else graphEmailService.sendEmailWithAttachment(to, line, htmlBody, "lich-hop.ics", WorkMeetingIcs.CONTENT_TYPE, ics);
                    if (!urgent) mailDispatcher.pauseBulk(bulkDelayMs);
                };
                if (urgent) mailDispatcher.submitTicketMail(to + " | " + line, mail);
                else mailDispatcher.submitBulk(to + " | " + line, mail);
            }
        } catch (Exception e) {
            log.error("[MAIL] Không xếp được mail \"{}\": {}", subject, e.getMessage(), e);
        }
    }

    /**
     * Địa chỉ của tài khoản có handle này. Không dùng thẳng địa chỉ người dùng gõ: ô người phụ trách nhận chữ tự do,
     * gõ mail ngoài công ty vào đó thì hộp thư hệ thống không được gửi ra ngoài.
     */
    private String addressOf(String who) {
        return addressOf(who, appUserRepository.findAllNamesAndEmails());
    }

    private String addressOf(String who, List<AppUserRepository.NameAndEmail> accounts) {
        String handle = WorkReportPeopleNames.handleOf(who);
        if (handle.isEmpty()) return null;
        List<String> found = accounts.stream()
                .map(AppUserRepository.NameAndEmail::getEmail)
                .filter(e -> e != null && e.contains("@") && handle.equals(WorkReportPeopleNames.handleOf(e)))
                .map(e -> e.trim().toLowerCase()).distinct().toList();
        if (found.size() > 1) return null; // hai người trùng tài khoản: thà thiếu mail còn hơn gửi nhầm
        if (!found.isEmpty()) return found.get(0);
        // "admin", "tin"... là tên tắt đã khai sẵn. Tra theo mã nhân viên có thể ra mail riêng: chỉ nhận mail công ty
        String alias = emailService.resolveEmail(handle);
        return alias != null && alias.trim().toLowerCase(Locale.ROOT).endsWith("@midomax.vn") ? alias.trim() : null;
    }

    private static String priorityLabel(String priority) {
        if ("URGENT".equalsIgnoreCase(priority)) return "Khẩn cấp";
        if ("HIGH".equalsIgnoreCase(priority)) return "Cao";
        if ("LOW".equalsIgnoreCase(priority)) return "Thấp";
        return "Bình thường";
    }
}

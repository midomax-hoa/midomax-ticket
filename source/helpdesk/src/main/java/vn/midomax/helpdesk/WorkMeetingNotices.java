package vn.midomax.helpdesk;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Mail (kèm .ics) và chuông của lịch họp, gọi sau khi đã lưu xong. Người nhận = thành viên dự án lúc gửi; người vừa thao
 * tác vẫn nhận mail (cần tệp lịch) nhưng không nhận chuông. Tắt cờ mail thì chỉ còn chuông. Không hàm nào ném lỗi ra ngoài.
 */
@Component
public class WorkMeetingNotices {

    private static final Logger log = LoggerFactory.getLogger(WorkMeetingNotices.class);
    /** Cột notifications.title là varchar(255); message là TEXT 65.535 byte, mỗi ký tự tối đa 3 byte. */
    private static final int MAX_BELL_TITLE = 255, MAX_BELL_MESSAGE = 20_000;
    private static final String ADD_HINT = "Mở tệp đính kèm để thêm vào lịch Outlook.";

    private final WorkMeetingRepository meetings;
    private final WorkProjectService projects;
    private final WorkMailService mail;
    private final EmailService emailService;
    private final AppUserRepository users;
    private final String organizerEmail;

    public WorkMeetingNotices(WorkMeetingRepository meetings, WorkProjectService projects, WorkMailService mail,
                              EmailService emailService, AppUserRepository users,
                              @Value("${azure.graph.sender-email}") String organizerEmail) {
        this.meetings = meetings;
        this.projects = projects;
        this.mail = mail;
        this.emailService = emailService;
        this.users = users;
        this.organizerEmail = organizerEmail;
    }

    void invited(WorkMeeting m, String actor) {
        safely(m.getId(), () -> toMembers(m, actor, "Lịch họp mới: ", "LỊCH HỌP MỚI", ADD_HINT));
    }

    void rescheduled(WorkMeeting m, String actor) {
        safely(m.getId(), () -> toMembers(m, actor, "Đã đổi lịch họp: ", "ĐÃ ĐỔI LỊCH HỌP",
                "Lịch họp này đã thay đổi. Mở tệp đính kèm để cập nhật lịch Outlook. Nếu sau đó lịch hiện cả lịch cũ lẫn lịch mới"
                        + " thì hãy xoá lịch cũ" + (repeats(m) ? " (chọn xoá cả chuỗi)." : ".")));
    }

    /** Không kèm tệp lịch: mở tệp chỉ có thể thêm cuộc họp vào lịch, không xoá được. */
    void cancelled(WorkMeeting m, String actor) {
        safely(m.getId(), () -> toMembers(m, actor, "Đã huỷ họp: ", "ĐÃ HUỶ HỌP",
                "Cuộc họp này đã bị huỷ, bạn không cần tham dự. Nếu đã thêm vào lịch Outlook thì hãy tự xoá khỏi lịch"
                        + (repeats(m) ? ", nhớ chọn xoá cả chuỗi." : ".")));
    }

    /** Người mới vào dự án: gửi lời mời của các cuộc họp còn buổi sắp tới, chuông gộp làm một. */
    void welcome(Long projectId, List<String> handles, String actor) {
        safely(null, () -> {
            LocalDateTime now = LocalDateTime.now();
            List<WorkMeeting> upcoming = meetings.findByProjectIdInAndCancelledFalse(List.of(projectId)).stream()
                    .filter(m -> WorkMeetingOccurrences.next(m, now) != null)
                    .sorted(Comparator.comparing(m -> WorkMeetingOccurrences.next(m, now))).toList();
            if (upcoming.isEmpty()) return;
            WorkProject p = projects.find(projectId);
            WorkReportPeopleNames people = WorkReportPeopleNames.of(users.findAll());
            for (WorkMeeting m : upcoming) mailTo(handles, m, p, people, "Lịch họp: ", "LỊCH HỌP CỦA DỰ ÁN", ADD_HINT);
            bell(handles, actor, "🗓️ Lịch họp của dự án " + p.getName(), upcoming.stream()
                    .map(m -> m.getTitle() + " (" + WorkMeetingText.when(WorkMeetingOccurrences.next(m, now), m.getDurationMinutes()) + ")")
                    .collect(Collectors.joining("; ")), projectTab(p.getId()));
        });
    }

    /** Nhắc một buổi sắp bắt đầu. Mail còn nằm trong hàng đợi khi buổi họp đã bắt đầu thì bỏ. */
    void remind(WorkMeeting m, LocalDateTime at) {
        WorkProject p = projects.find(m.getProjectId());
        List<String> handles = handlesOf(m);
        String subject = "Sắp họp lúc " + WorkMeetingText.time(at) + ": " + m.getTitle();
        bell(handles, null, "⏰ " + subject, message(m, p, at), link(m));
        String html = page("SẮP ĐẾN GIỜ HỌP", m, p, WorkReportPeopleNames.of(users.findAll()), at, null);
        mail.sendUrgent(handles, "[Lịch họp] " + subject, html, at);
    }

    private void toMembers(WorkMeeting m, String actor, String prefix, String header, String hint) {
        WorkProject p = projects.find(m.getProjectId());
        List<String> handles = handlesOf(m);
        WorkReportPeopleNames people = WorkReportPeopleNames.of(users.findAll());
        mailTo(handles, m, p, people, prefix, header, hint);
        bell(handles, actor, "🗓️ " + prefix + m.getTitle(),
                message(m, p, nextOf(m)) + " — " + people.name(actor), m.isCancelled() ? projectTab(p.getId()) : link(m));
    }

    private void mailTo(Collection<String> handles, WorkMeeting m, WorkProject p, WorkReportPeopleNames people,
                        String prefix, String header, String hint) {
        mail.sendBulk(handles, "[Lịch họp] " + prefix + m.getTitle(), page(header, m, p, people, nextOf(m), hint),
                m.isCancelled() ? null : WorkMeetingIcs.build(m, p.getName(), mail.url(link(m)), organizerEmail), null);
    }

    private String page(String header, WorkMeeting m, WorkProject p, WorkReportPeopleNames people, LocalDateTime at, String hint) {
        String join = m.isCancelled() ? null : WorkMeetingText.joinUrl(m.getLocation());
        String rows = WorkMailLayout.row("Dự án", p.getName())
                + WorkMailLayout.row("Loại cuộc họp", m.getType().getLabel())
                + WorkMailLayout.row(repeats(m) ? "Buổi tới" : "Thời gian",
                        WorkMeetingText.when(at, m.getDurationMinutes()))
                + WorkMailLayout.row("Lặp lại", WorkMeetingText.repeat(m))
                + WorkMailLayout.row("Nơi họp", join == null ? m.getLocation() : null)
                + WorkMailLayout.row("Người đặt lịch", people.name(m.getCreatedBy()));
        StringBuilder html = new StringBuilder();
        if (hint != null) html.append("<p style='font-size:14px;line-height:1.6;'>").append(WorkMailLayout.escape(hint)).append("</p>");
        html.append(WorkMailLayout.table(rows));
        if (join != null) {
            html.append("<p style='font-size:14px;'><b>Vào họp:</b> <a href='").append(WorkMailLayout.escape(join)).append("'>")
                    .append(WorkMailLayout.escape(join)).append("</a></p>");
        }
        if (m.getAgenda() != null) {
            html.append("<p style='font-size:14px;line-height:1.6;'><b>Nội dung họp:</b><br>")
                    .append(WorkMailLayout.escape(m.getAgenda()).replaceAll("\\r\\n|\\r|\\n", "<br>")).append("</p>");
        }
        return m.isCancelled()
                ? WorkMailLayout.page(header, m.getTitle(), html.toString(), "Xem lịch họp của dự án", mail.url(projectTab(p.getId())))
                : WorkMailLayout.page(header, m.getTitle(), html.toString(), "Xem cuộc họp", mail.url(link(m)));
    }

    /** Chuông cho từng người, trừ người vừa thao tác; một chuông lỗi không làm mất các chuông khác. */
    private void bell(Collection<String> handles, String actor, String title, String message, String link) {
        for (String h : handles) {
            if (h.equals(actor)) continue;
            try {
                emailService.notifyBell(h, WorkMeetingText.cut(title, MAX_BELL_TITLE), WorkMeetingText.cut(message, MAX_BELL_MESSAGE), "REPORT", link);
            } catch (Exception e) {
                log.error("[LỊCH HỌP] Không gửi được chuông cho {}: {}", h, e.getMessage());
            }
        }
    }

    private List<String> handlesOf(WorkMeeting m) {
        return projects.members(m.getProjectId()).stream().map(WorkProjectMember::getHandle).toList();
    }

    private static boolean repeats(WorkMeeting m) {
        return m.getRepeatRule() != WorkMeeting.Repeat.NONE;
    }

    private static LocalDateTime nextOf(WorkMeeting m) {
        LocalDateTime next = WorkMeetingOccurrences.next(m, LocalDateTime.now());
        return next == null ? m.getStartAt() : next;
    }

    private static String message(WorkMeeting m, WorkProject p, LocalDateTime at) {
        return "Dự án " + p.getName() + " — " + WorkMeetingText.when(at, m.getDurationMinutes())
                + (m.getLocation() == null ? "" : " — " + m.getLocation());
    }

    private static String link(WorkMeeting m) {
        return "/work-reports/meetings/" + m.getId();
    }

    private static String projectTab(Long projectId) {
        return "/work-reports/projects/" + projectId + "?tab=meetings";
    }

    private static void safely(Long meetingId, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            log.error("[LỊCH HỌP] Không báo được cho thành viên (cuộc họp {}): {}", meetingId, e.getMessage(), e);
        }
    }
}

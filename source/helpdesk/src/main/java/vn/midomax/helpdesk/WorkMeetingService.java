package vn.midomax.helpdesk;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Đặt, sửa, huỷ lịch họp của dự án (PO / Scrum Master). Chỉ ghi dữ liệu: gửi mail và chuông là việc của
 * {@link WorkMeetingNotices}, gọi SAU khi lưu xong. Sửa là sửa cả chuỗi; các buổi đã qua chỉ còn là lịch sử.
 * Luật nghiệp vụ sai → IllegalStateException (hiện nguyên văn cho người dùng); không có quyền → 403 / 404.
 * Khoá dòng dự án rồi mới đọc, như {@link WorkSprintService}.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class WorkMeetingService {

    static final int MAX_TITLE = 200, MAX_LOCATION = 1000, MAX_AGENDA = 10_000, MAX_MONTHS = 6, MAX_DAYS_AHEAD = 180;
    static final List<Integer> DURATIONS = List.of(15, 30, 45, 60, 90, 120, 180, 240);
    static final List<Integer> REMINDERS = List.of(10, 15, 30, 60);

    public record Form(WorkMeeting.Type type, String title, LocalDateTime startAt, Integer durationMinutes,
                       WorkMeeting.Repeat repeat, LocalDate repeatUntil, String location, String agenda,
                       Integer remindMinutes, Long sprintId) {}

    /** rescheduled: đổi giờ, thời lượng, cách lặp hoặc nơi họp — phải báo mọi người. */
    public record Saved(WorkMeeting meeting, boolean rescheduled) {}

    private final WorkMeetingRepository meetings;
    private final WorkProjectRepository projectRepository;
    private final WorkSprintRepository sprints;
    private final WorkProjectService projects;

    public WorkMeetingService(WorkMeetingRepository meetings, WorkProjectRepository projectRepository,
                              WorkSprintRepository sprints, WorkProjectService projects) {
        this.meetings = meetings;
        this.projectRepository = projectRepository;
        this.sprints = sprints;
        this.projects = projects;
    }

    /** Cuộc họp (kể cả đã huỷ) nếu người này ở trong dự án; người ngoài nhận null như khi không tồn tại. */
    @Transactional(readOnly = true)
    public WorkMeeting findVisible(Long meetingId, String me) {
        return meetings.findById(meetingId).filter(m -> projects.roleOf(m.getProjectId(), me) != null).orElse(null);
    }

    public WorkMeeting create(Long projectId, Form form, String me) {
        lockForManager(projectId, me);
        WorkMeeting m = new WorkMeeting();
        m.setProjectId(projectId);
        m.setCreatedBy(WorkReportPeopleNames.handleOf(me));
        apply(m, form);
        if (!m.getStartAt().isAfter(LocalDateTime.now())) throw new IllegalStateException("Giờ họp đã qua. Hãy chọn ngày giờ sắp tới.");
        return meetings.save(m);
    }

    /** version: bản lịch họp mà người sửa đang thấy; đã có người lưu bản khác thì từ chối, kẻo ghi đè. */
    public Saved update(Long projectId, Long meetingId, Integer version, Form form, String me) {
        return update(projectId, meetingId, version, form, me, LocalDateTime.now());
    }

    Saved update(Long projectId, Long meetingId, Integer version, Form form, String me, LocalDateTime now) {
        lockForManager(projectId, me);
        WorkMeeting m = activeMeeting(projectId, meetingId);
        if (!Objects.equals(version, m.getVersion())) {
            throw new IllegalStateException("Có người vừa sửa lịch họp này sau khi bạn mở trang nên chưa lưu. "
                    + "Hãy tải lại trang (F5) để thấy bản mới nhất rồi sửa lại; những gì bạn vừa gõ còn ở đây nếu cần chép lại.");
        }
        List<Object> before = schedule(m);
        boolean finishedToday = WorkMeetingOccurrences.finishedToday(m, now);
        apply(m, form);
        if (finishedToday) skipToday(m, now);
        requireUpcoming(m, "Với ngày giờ này thì mọi buổi họp đều đã qua. Hãy chọn ngày giờ sắp tới.");
        boolean rescheduled = !before.equals(schedule(m));
        m.setVersion(m.getVersion() + 1);
        return new Saved(meetings.save(m), rescheduled);
    }

    public WorkMeeting cancel(Long projectId, Long meetingId, String me) {
        lockForManager(projectId, me);
        WorkMeeting m = activeMeeting(projectId, meetingId);
        requireUpcoming(m, "Cuộc họp này đã diễn ra xong nên không cần huỷ.");
        m.setCancelled(true);
        m.setVersion(m.getVersion() + 1);
        return meetings.save(m);
    }

    // ===== Luật dùng chung =====

    private void lockForManager(Long projectId, String me) {
        WorkProject p = projectRepository.lockById(projectId == null ? -1L : projectId).orElseThrow(WorkMeetingService::notFound);
        WorkProjectRole role = projects.roleOf(projectId, me);
        if (role == null || !role.canManageWork()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ Product Owner hoặc Scrum Master của dự án mới đặt được lịch họp.");
        }
        if (p.isClosed()) throw new IllegalStateException("Dự án đã đóng. Hãy mở lại dự án trước khi đặt hoặc sửa lịch họp.");
    }

    private WorkMeeting activeMeeting(Long projectId, Long meetingId) {
        WorkMeeting m = meetings.findById(meetingId == null ? -1L : meetingId)
                .filter(x -> x.getProjectId().equals(projectId)).orElseThrow(WorkMeetingService::notFound);
        if (m.isCancelled()) throw new IllegalStateException("Cuộc họp này đã bị huỷ.");
        return m;
    }

    /**
     * Buổi hôm nay đã họp xong mà giờ mới của chuỗi lại rơi vào lát nữa: dời ngày đầu của chuỗi sang buổi kế tiếp, để
     * trang web, mail, tệp lịch và lời nhắc cùng không có buổi thứ hai trong hôm nay.
     */
    private static void skipToday(WorkMeeting m, LocalDateTime now) {
        LocalDateTime next = WorkMeetingOccurrences.next(m, now);
        if (m.getRepeatRule() == WorkMeeting.Repeat.NONE || next == null || !next.toLocalDate().equals(now.toLocalDate())) return;
        m.setStartAt(WorkMeetingOccurrences.all(m).stream().filter(d -> d.toLocalDate().isAfter(now.toLocalDate())).findFirst()
                .orElseThrow(() -> new IllegalStateException("Buổi hôm nay đã họp xong và sau hôm nay lịch lặp này không còn buổi nào. "
                        + "Hãy chọn ngày cuối muộn hơn.")));
    }

    private static void requireUpcoming(WorkMeeting m, String message) {
        if (WorkMeetingOccurrences.next(m, LocalDateTime.now()) == null) throw new IllegalStateException(message);
    }

    private static List<Object> schedule(WorkMeeting m) {
        return List.of(m.getStartAt(), m.getDurationMinutes(), m.getRepeatRule(),
                Objects.toString(m.getRepeatUntil(), ""), Objects.toString(m.getLocation(), ""));
    }

    private void apply(WorkMeeting m, Form f) {
        String title = line(f.title());
        if (title == null) throw new IllegalStateException("Hãy đặt tên cho cuộc họp.");
        if (title.length() > MAX_TITLE) throw new IllegalStateException("Tên cuộc họp tối đa " + MAX_TITLE + " ký tự.");
        if (f.startAt() == null) throw new IllegalStateException("Hãy chọn ngày và giờ họp.");
        LocalDate day = f.startAt().toLocalDate();
        if (day.isAfter(LocalDate.now().plusDays(MAX_DAYS_AHEAD))) { // tab Lịch chỉ hiện 180 ngày tới
            throw new IllegalStateException("Chỉ đặt lịch trước được tối đa " + MAX_DAYS_AHEAD + " ngày. Hãy kiểm tra lại ngày họp.");
        }
        if (f.durationMinutes() == null || !DURATIONS.contains(f.durationMinutes())) throw new IllegalStateException("Hãy chọn thời lượng trong danh sách.");
        if (f.remindMinutes() != null && !REMINDERS.contains(f.remindMinutes())) throw new IllegalStateException("Hãy chọn thời điểm nhắc trong danh sách.");
        String location = line(f.location());
        if (location != null && location.length() > MAX_LOCATION) throw new IllegalStateException("Nơi họp tối đa " + MAX_LOCATION + " ký tự.");
        String agenda = f.agenda() == null || f.agenda().isBlank() ? null : f.agenda().trim();
        if (agenda != null && agenda.length() > MAX_AGENDA) throw new IllegalStateException("Nội dung họp tối đa " + MAX_AGENDA + " ký tự.");
        if (f.sprintId() != null && !m.getProjectId().equals(sprints.projectIdOf(f.sprintId()))) {
            throw new IllegalStateException("Sprint đã chọn không còn trong dự án này. Hãy tải lại trang và chọn lại.");
        }
        m.setRepeatUntil(repeatUntil(f, day));
        m.setRepeatRule(f.repeat());
        m.setType(f.type());
        m.setTitle(title);
        m.setStartAt(f.startAt());
        m.setDurationMinutes(f.durationMinutes());
        m.setLocation(location);
        m.setAgenda(agenda);
        m.setRemindMinutes(f.remindMinutes());
        m.setSprintId(f.sprintId());
    }

    private static LocalDate repeatUntil(Form f, LocalDate day) {
        if (f.repeat() == WorkMeeting.Repeat.NONE) return null;
        if (f.repeat() == WorkMeeting.Repeat.WEEKDAYS && WorkMeetingOccurrences.isWeekend(day)) {
            throw new IllegalStateException("Lịch lặp thứ 2 đến thứ 6 phải bắt đầu vào một ngày làm việc. Hãy chọn lại ngày họp đầu tiên.");
        }
        if (f.repeatUntil() == null) throw new IllegalStateException("Hãy chọn ngày cuối của lịch lặp.");
        if (f.repeatUntil().isBefore(day)) throw new IllegalStateException("Ngày cuối của lịch lặp phải từ ngày họp đầu tiên trở đi.");
        if (f.repeatUntil().isAfter(day.plusMonths(MAX_MONTHS))) {
            throw new IllegalStateException("Lịch lặp kéo dài tối đa " + MAX_MONTHS + " tháng.");
        }
        return f.repeatUntil();
    }

    /** Một dòng chữ: bỏ xuống dòng và khoảng trắng thừa; trống → null. */
    private static String line(String raw) {
        return raw == null || raw.isBlank() ? null : raw.replaceAll("[\\s\\u0085\\u2028\\u2029]+", " ").trim();
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cuộc họp.");
    }
}

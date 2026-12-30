package vn.midomax.helpdesk;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Objects;

/**
 * Lưu biên bản cuối sprint: PO / Scrum Master ghi cho sprint đang chạy hoặc đã đóng, khi dự án còn mở.
 * Khoá dòng dự án rồi mới đọc, như {@link WorkSprintService}, nên không đè lên việc bắt đầu / đóng sprint đang diễn ra.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class WorkSprintNotesService {

    static final int MAX_TEXT = 5000;

    public record Form(String reviewNote, String retroGood, String retroImprove, String retroActions) {}

    private final WorkSprintRepository sprints;
    private final WorkProjectRepository projectRepository;
    private final WorkProjectService projects;

    public WorkSprintNotesService(WorkSprintRepository sprints, WorkProjectRepository projectRepository,
                                  WorkProjectService projects) {
        this.sprints = sprints;
        this.projectRepository = projectRepository;
        this.projects = projects;
    }

    /** version: bản biên bản mà người sửa đang thấy; đã có người lưu bản khác thì từ chối, kẻo ghi đè. */
    public WorkSprint save(Long projectId, Long sprintId, Integer version, Form form, String me) {
        WorkProject p = projectRepository.lockById(projectId == null ? -1L : projectId).orElseThrow(WorkSprintNotesService::notFound);
        // Người ngoài dự án (kể cả Admin) nhận đúng câu trả lời như khi sprint không tồn tại
        WorkProjectRole role = projects.roleOf(p.getId(), me);
        if (role == null) throw notFound();
        if (!role.canManageWork()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ Product Owner hoặc Scrum Master của dự án mới ghi được biên bản.");
        }
        if (p.isClosed()) throw new IllegalStateException("Dự án đã đóng nên chỉ xem được biên bản.");
        WorkSprint s = sprints.findById(sprintId == null ? -1L : sprintId)
                .filter(x -> x.getProjectId().equals(p.getId())).orElseThrow(WorkSprintNotesService::notFound);
        if (WorkSprint.PLANNED.equals(s.getStatus())) {
            throw new IllegalStateException("Sprint chưa bắt đầu nên chưa có biên bản.");
        }
        if (!Objects.equals(version, s.getNotesVersion())) {
            throw new IllegalStateException("Có người vừa sửa biên bản này sau khi bạn mở trang nên chưa lưu. "
                    + "Hãy tải lại trang (F5) để thấy bản mới nhất rồi sửa lại; những gì bạn vừa gõ còn ở đây nếu cần chép lại.");
        }
        String review = clean(form.reviewNote(), "Kết quả review");
        String good = clean(form.retroGood(), "Điều làm tốt");
        String improve = clean(form.retroImprove(), "Điều cần cải thiện");
        String actions = clean(form.retroActions(), "Việc cần làm ở sprint sau");
        if (s.getNotesAt() == null && review == null && good == null && improve == null && actions == null) {
            throw new IllegalStateException("Hãy ghi ít nhất một ô trước khi lưu.");
        }
        s.writeNotes(review, good, improve, actions, WorkReportPeopleNames.handleOf(me));
        return sprints.save(s);
    }

    /** Xuống dòng trình duyệt gửi là CRLF, còn maxlength của ô nhập đếm là một ký tự. Để trống → null. */
    private static String clean(String raw, String field) {
        if (raw == null || raw.isBlank()) return null;
        String text = raw.replace("\r\n", "\n").strip();
        if (text.length() > MAX_TEXT) throw new IllegalStateException("Ô \"" + field + "\" tối đa " + MAX_TEXT + " ký tự.");
        return text;
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy sprint.");
    }
}

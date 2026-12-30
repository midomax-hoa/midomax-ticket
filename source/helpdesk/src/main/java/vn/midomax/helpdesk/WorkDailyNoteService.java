package vn.midomax.helpdesk;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Lưu ghi chép daily: người trong dự án ghi cho CHÍNH MÌNH, chỉ cho ngày hôm nay, khi dự án còn mở.
 * Khoá dòng dự án trước rồi mới đọc (như WorkSprintService) nên hai tab trình duyệt cùng bấm lưu không đụng khoá
 * duy nhất: bản lưu sau ghi đè bản trước.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class WorkDailyNoteService {

    static final int MAX_TEXT = 2000;

    private static final Pattern TRAILING_PUNCTUATION = Pattern.compile("[\\s.!?,;:…]+$");
    /** "" = ô chỉ có dấu câu ("."). */
    private static final Set<String> NOTHING = Set.of("", "-", "--", "không", "khong", "không có", "khong co",
            "không có gì", "khong co gi", "không vướng", "khong vuong", "không vướng gì", "khong vuong gi",
            "ko", "k", "ko có", "ko co", "no", "none", "n/a", "chưa", "chua", "chưa có", "chua co");

    /** day: ngày của form lúc mở trang. */
    public record Form(LocalDate day, String done, String plan, String blocker) {}

    /** newlyBlocked: ô "Đang vướng" vừa từ trống thành có chữ, cần báo PO / Scrum Master. */
    public record Saved(WorkProject project, WorkDailyNote note, boolean newlyBlocked) {}

    private final WorkDailyNoteRepository notes;
    private final WorkProjectRepository projectRepository;
    private final WorkProjectService projects;

    public WorkDailyNoteService(WorkDailyNoteRepository notes, WorkProjectRepository projectRepository,
                                WorkProjectService projects) {
        this.notes = notes;
        this.projectRepository = projectRepository;
        this.projects = projects;
    }

    public Saved save(Long projectId, Form form, String me) {
        WorkProject p = projectRepository.lockById(projectId == null ? -1L : projectId).orElseThrow(WorkDailyNoteService::notFound);
        // Người ngoài dự án (kể cả Admin) nhận đúng câu trả lời như khi dự án không tồn tại
        if (projects.roleOf(p.getId(), me) == null) throw notFound();
        if (p.isClosed()) throw new IllegalStateException("Dự án đã đóng nên chỉ xem được ghi chép daily.");
        LocalDate today = LocalDate.now();
        if (!today.equals(form.day())) {
            throw new IllegalStateException("Chỉ ghi được cho hôm nay. Trang này mở từ hôm khác: hãy xem lại chữ bên dưới rồi bấm lưu lần nữa.");
        }
        String done = clean(form.done(), "Hôm qua đã làm");
        String plan = clean(form.plan(), "Hôm nay sẽ làm");
        String blocker = realBlocker(clean(form.blocker(), "Đang vướng gì"));
        if (done == null && plan == null && blocker == null) {
            throw new IllegalStateException("Hãy ghi ít nhất một ô trước khi lưu.");
        }
        String handle = WorkReportPeopleNames.handleOf(me);
        WorkDailyNote note = notes.findByProjectIdAndHandleAndNoteDate(p.getId(), handle, today)
                .orElseGet(() -> new WorkDailyNote(p.getId(), handle, today));
        boolean newlyBlocked = note.getBlocker() == null && blocker != null;
        note.write(done, plan, blocker);
        return new Saved(p, notes.save(note), newlyBlocked);
    }

    /** Trả lời "Không" cho câu "Đang vướng gì" là không vướng. Chỉ khớp CẢ ô: "không có xe" vẫn là vướng. */
    private static String realBlocker(String text) {
        if (text == null) return null;
        String answer = TRAILING_PUNCTUATION.matcher(Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT)).replaceAll("");
        return NOTHING.contains(answer) ? null : text;
    }

    /** Xuống dòng trình duyệt gửi là CRLF, còn maxlength của ô nhập đếm là một ký tự. Để trống → null. */
    private static String clean(String raw, String field) {
        if (raw == null || raw.isBlank()) return null;
        String text = raw.replace("\r\n", "\n").strip();
        if (text.length() > MAX_TEXT) throw new IllegalStateException("Ô \"" + field + "\" tối đa " + MAX_TEXT + " ký tự.");
        return text;
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy dự án.");
    }
}

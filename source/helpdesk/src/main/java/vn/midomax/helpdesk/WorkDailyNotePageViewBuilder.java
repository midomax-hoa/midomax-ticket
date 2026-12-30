package vn.midomax.helpdesk;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/** Dữ liệu tab Daily ở trang dự án. KHÔNG kiểm vai trò: controller chỉ gọi khi người xem ở trong dự án. */
@Component
public class WorkDailyNotePageViewBuilder {

    public record Person(String name, String initial, int color) {}

    /** Ghi chép của một người trong ngày đang xem; updated: giờ lưu lần cuối. */
    public record Entry(Person person, String done, String plan, String blocker, String updated) {}

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final WorkDailyNoteRepository notes;
    private final WorkProjectService projects;

    WorkDailyNotePageViewBuilder(WorkDailyNoteRepository notes, WorkProjectService projects) {
        this.notes = notes;
        this.projects = projects;
    }

    /** Ngày trên URL; thiếu, sai, quá xa trong quá khứ hoặc ở tương lai thì là hôm nay. */
    static LocalDate day(String raw) {
        LocalDate today = LocalDate.now();
        if (raw == null) return today;
        try {
            LocalDate day = LocalDate.parse(raw.trim());
            return day.isAfter(today) || day.getYear() < 2000 ? today : day;
        } catch (DateTimeParseException e) {
            return today;
        }
    }

    Map<String, Object> tab(WorkProject project, String me, LocalDate day, WorkReportPeopleNames people) {
        LocalDate today = LocalDate.now();
        String handle = WorkReportPeopleNames.handleOf(me);
        List<WorkDailyNote> ofDay = notes.findByProjectIdAndNoteDate(project.getId(), day);
        Comparator<String> byName = people.byName();

        Map<String, Object> model = new HashMap<>();
        // Người đang vướng lên đầu
        model.put("dailyEntries", ofDay.stream()
                .sorted(Comparator.comparing((WorkDailyNote n) -> n.getBlocker() == null)
                        .thenComparing(WorkDailyNote::getHandle, byName))
                .map(n -> new Entry(person(n.getHandle(), people), n.getDone(), n.getPlan(), n.getBlocker(),
                        n.getUpdatedAt() == null ? null : n.getUpdatedAt().format(TIME)))
                .toList());
        Set<String> written = new HashSet<>();
        ofDay.forEach(n -> written.add(n.getHandle()));
        // "Chưa ghi" chỉ có nghĩa khi còn ghi được (hôm nay, dự án mở): ngày cũ không biết lúc đó ai đã ở trong dự án
        boolean canWrite = day.equals(today) && !project.isClosed();
        model.put("dailyMissing", !canWrite ? List.of() : projects.members(project.getId()).stream()
                .map(WorkProjectMember::getHandle)
                .filter(h -> !written.contains(h))
                .sorted(byName)
                .map(h -> person(h, people))
                .toList());

        model.put("dailyDate", day.toString());
        model.put("dailyDateLabel", day.format(DATE));
        model.put("dailyIsToday", day.equals(today));
        model.put("dailyPrev", day.minusDays(1).toString());
        model.put("dailyNext", day.isBefore(today) ? day.plusDays(1).toString() : null);
        if (canWrite) {
            form(model, project.getId(), ofDay.stream().filter(n -> n.getHandle().equals(handle)).findFirst().orElse(null), handle, today);
        }
        return model;
    }

    /** Đã ghi hôm nay thì hiện lại để sửa; chưa ghi thì "Hôm qua đã làm" lấy từ "Hôm nay sẽ làm" của lần ghi trước. */
    private void form(Map<String, Object> model, Long projectId, WorkDailyNote mine, String handle, LocalDate today) {
        Map<String, String> saved = new HashMap<>();
        if (mine != null) {
            saved.put("done", mine.getDone());
            saved.put("plan", mine.getPlan());
            saved.put("blocker", mine.getBlocker());
        } else {
            notes.findFirstByProjectIdAndHandleAndNoteDateBeforeOrderByNoteDateDesc(projectId, handle, today)
                    .filter(last -> last.getPlan() != null)
                    .ifPresent(last -> {
                        saved.put("done", last.getPlan());
                        model.put("dailyPrefilledFrom", last.getNoteDate().format(DATE));
                    });
        }
        model.put("dailySaved", saved);
        model.put("dailyWritten", mine != null);
    }

    private static Person person(String handle, WorkReportPeopleNames people) {
        return new Person(people.name(handle), people.initial(handle), WorkReportTimelineAndDashboardViewBuilder.colorOf(handle));
    }
}

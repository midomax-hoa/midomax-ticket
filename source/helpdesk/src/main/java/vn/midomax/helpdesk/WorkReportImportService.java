package vn.midomax.helpdesk;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Nhập công việc / dự án cũ từ file mẫu vào Theo dõi công việc — TẤT CẢ HOẶC KHÔNG:
 * còn 1 dòng sai (định dạng, tài khoản không có, việc cha không thấy...) thì không lưu dòng nào,
 * trả danh sách lỗi theo số dòng. Người nhập là người tạo mọi công việc (thấy được tất cả).
 */
@Service
public class WorkReportImportService {

    /** projectNames: tên dự án của các việc cha vừa lưu. */
    public record Result(int parents, int children, List<String> errors, Set<String> projectNames) {
        public boolean ok() { return errors.isEmpty(); }
    }

    @Autowired private WorkReportService workReportService;
    @Autowired private AppUserRepository appUserRepository;

    @Transactional
    public Result importFile(InputStream in, String actorHandle) throws IOException {
        WorkReportImportParser.Parsed parsed = WorkReportImportParser.parse(in);
        List<String> errors = new ArrayList<>(parsed.errors());
        List<WorkReportImportParser.Line> lines = parsed.lines();

        Set<String> accounts = new HashSet<>();
        for (AppUser u : appUserRepository.findAll()) accounts.add(WorkReportPeopleNames.handleOf(u.getEmail()));
        accounts.add(actorHandle);

        // Việc cha trong file, khoá = dự án + tên (không dấu, không hoa thường)
        // (thêm khoá dự án trống + tên: việc con không ghi dự án thì tìm theo tên trong cả file)
        Map<String, List<WorkReportImportParser.Line>> parentsByKey = new HashMap<>();
        for (WorkReportImportParser.Line l : lines) {
            if (!l.parent().isEmpty()) continue;
            for (String k : List.of(key(l.project(), l.title()), key("", l.title()))) {
                parentsByKey.computeIfAbsent(k, x -> new ArrayList<>()).add(l);
            }
        }
        for (WorkReportImportParser.Line l : lines) {
            List<String> e = new ArrayList<>();
            String a = WorkReportPeopleNames.handleOf(l.assignee());
            if (!a.isEmpty() && !accounts.contains(a)) e.add("không có tài khoản phụ trách \"" + l.assignee() + "\"");
            for (String w : l.watchers().split(",")) {
                String h = WorkReportPeopleNames.handleOf(w);
                if (!h.isEmpty() && !accounts.contains(h)) e.add("không có tài khoản theo dõi \"" + w.trim() + "\"");
            }
            if (!l.parent().isEmpty()) {
                List<WorkReportImportParser.Line> p = parentsByKey.get(key(l.project(), l.parent()));
                if (p == null) e.add("không thấy việc cha \"" + l.parent() + "\"" + (l.project().isEmpty() ? "" : " trong dự án \"" + l.project() + "\"") + " của file");
                else if (p.size() > 1) e.add("việc cha \"" + l.parent() + "\" bị trùng tên ở các dòng "
                        + p.stream().map(x -> String.valueOf(x.excelRow())).toList()
                        + (l.project().isEmpty() ? ", hãy điền thêm Dự án cho việc con" : ""));
                if (WorkReport.STATUS_BACKLOG.equals(l.status())) e.add("\"Để sau\" chỉ dùng cho việc cha");
            }
            if (!e.isEmpty()) errors.add("Dòng " + l.excelRow() + ": " + String.join("; ", e));
        }
        if (!errors.isEmpty()) {
            errors.sort(Comparator.comparingInt(WorkReportImportService::rowOf));
            return new Result(0, 0, errors, Set.of());
        }

        Map<Integer, Long> savedParents = new HashMap<>();
        Set<String> projectNames = new LinkedHashSet<>();
        int parents = 0, children = 0;
        for (WorkReportImportParser.Line l : lines) {
            if (!l.parent().isEmpty()) continue;
            WorkReport saved = workReportService.saveReport(toReport(l, l.project(), null, actorHandle));
            savedParents.put(l.excelRow(), saved.getId());
            projectNames.add(saved.getProjectName());
            parents++;
        }
        for (WorkReportImportParser.Line l : lines) {
            if (l.parent().isEmpty()) continue;
            WorkReportImportParser.Line p = parentsByKey.get(key(l.project(), l.parent())).get(0);
            workReportService.saveReport(toReport(l, p.project(), savedParents.get(p.excelRow()), actorHandle));
            children++;
        }
        return new Result(parents, children, errors, projectNames);
    }

    private static WorkReport toReport(WorkReportImportParser.Line l, String project, Long parentId, String actor) {
        WorkReport r = new WorkReport();
        r.setParentId(parentId);
        r.setProjectName(project);
        r.setTaskTitle(l.title());
        String a = WorkReportPeopleNames.handleOf(l.assignee());
        r.setAssignee(a.isEmpty() ? actor : a);
        r.setCreatedBy(actor);
        StringJoiner w = new StringJoiner(", ");
        for (String x : l.watchers().split(",")) {
            String h = WorkReportPeopleNames.handleOf(x);
            if (!h.isEmpty()) w.add(h);
        }
        if (w.length() > 0) r.setWatchers(w.toString());

        int progress = l.progress() == null ? 0 : l.progress();
        String status = l.status();
        if ("COMPLETED".equals(status) || progress == 100) {
            status = "COMPLETED";
            progress = 100;
            LocalDate done = l.done() != null ? l.done() : l.due();
            r.setCompletedAt(done != null ? done.atTime(17, 0) : LocalDateTime.now());
            r.setOwnerConfirmed(parentId == null); // việc cha đã xong từ trước = người tạo đã chốt
        }
        r.setStatus(status);
        r.setProgressPercentage(progress);
        LocalDateTime start = l.start() != null ? l.start().atTime(8, 0) : LocalDateTime.now();
        r.setStartDate(start);
        r.setCreatedAt(start);
        if (l.due() != null) r.setDueDate(l.due().atTime(23, 59));
        r.setPriority(l.priority());
        r.setDailyReport(l.note());
        return r;
    }

    private static String key(String project, String title) {
        return WorkReportImportParser.key(project) + "|" + WorkReportImportParser.key(title);
    }

    private static int rowOf(String err) {
        try {
            return Integer.parseInt(err.replaceAll("^Dòng (\\d+):.*$", "$1"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}

package vn.midomax.helpdesk;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Dựng dữ liệu cho 2 chế độ xem kiểu Trello của trang Báo cáo công việc:
 * - Bảng (Board): mỗi trạng thái một cột, mỗi báo cáo cha một thẻ (kéo-thả bằng SortableJS ở client).
 * - Lịch (Calendar): danh sách sự kiện cho FullCalendar, đặt theo hạn chót (hoặc ngày bắt đầu).
 * Đầu vào là danh sách ĐÃ áp quyền xem + bộ lọc người/dự án/trạng thái ở controller,
 * nên class này không tự kiểm tra quyền.
 */
@Component
public class WorkReportBoardAndCalendarViewBuilder {

    /** 3 cột mặc định (trùng dữ liệu V23) — dùng khi chưa có cột trong DB và cho chế độ Dòng thời gian. */
    static final List<WorkBoardColumn> DEFAULT_COLUMNS = List.of(
            new WorkBoardColumn(null, "Chưa bắt đầu", "PLANNING", 0),
            new WorkBoardColumn(null, "Đang thực hiện", "PROGRESS", 1),
            new WorkBoardColumn(null, "Hoàn thành", "COMPLETED", 2));

    /** Cột "Hoàn thành" chỉ giữ tối đa chừng này thẻ mới nhất để bảng không dài vô hạn. */
    static final int MAX_COMPLETED_CARDS = 60;

    private static final Map<String, Integer> PRIORITY_RANK = Map.of("URGENT", 0, "HIGH", 1, "NORMAL", 2, "LOW", 3);

    /** Một cột trên bảng: tên tự đặt + trạng thái gốc của việc khi nằm trong cột. */
    public static class BoardColumn {
        private final Long id;
        private final String status, label, createdBy;
        private final List<WorkReport> cards;
        private final int hiddenCount;
        private final boolean review;

        BoardColumn(WorkBoardColumn c, List<WorkReport> cards, int hiddenCount) {
            this.id = c.getId(); this.status = c.getStatus(); this.label = c.getName(); this.createdBy = c.getCreatedBy();
            this.cards = cards; this.hiddenCount = hiddenCount; this.review = c.isReview();
        }
        /** Ô đánh giá (nhìn lại sau khi xong) — hiện liền sau các cột làm việc. */
        public boolean isReview() { return review; }
        public Long getId() { return id; }
        public String getStatus() { return status; }
        public String getLabel() { return label; }
        public String getCreatedBy() { return createdBy; }
        public List<WorkReport> getCards() { return cards; }
        /** Số thẻ hoàn thành cũ bị ẩn bớt (xem đầy đủ ở chế độ Danh sách). */
        public int getHiddenCount() { return hiddenCount; }
    }

    /** Đếm xong / tổng (việc con hoặc checklist) để hiện "3/5" trên thẻ. */
    public static class Tally {
        private int done, total;
        void add(boolean isDone) { total++; if (isDone) done++; }
        public int getDone() { return done; }
        public int getTotal() { return total; }
    }

    /**
     * Cột chưa xong luôn hiện đủ thẻ bất kể bộ lọc ngày (như Trello: việc đang dở không được "biến mất"),
     * còn cột Hoàn thành áp bộ lọc ngày theo mốc hoàn thành và cắt còn {@link #MAX_COMPLETED_CARDS} thẻ.
     */
    public List<BoardColumn> buildBoard(List<WorkReport> filtered, String dateFilter, LocalDate today) {
        return buildBoard(filtered, dateFilter, today, DEFAULT_COLUMNS);
    }

    /**
     * Thẻ nằm ở cột đã kéo vào (board_column_id) nếu cột còn và cùng trạng thái với việc; ngược lại
     * (việc mới, đổi trạng thái ở nơi khác, cột bị xoá) về cột đầu tiên có cùng trạng thái.
     * Trong cột: thẻ đã được sắp tay lên trước theo board_position, còn lại theo thứ tự tự động như cũ.
     */
    public List<BoardColumn> buildBoard(List<WorkReport> filtered, String dateFilter, LocalDate today,
                                        List<WorkBoardColumn> boardColumns) {
        return layout(filtered.stream().filter(r -> r.getParentId() == null || r.getParentId() <= 0).collect(Collectors.toList()),
                dateFilter, today, boardColumns, null);
    }

    /** Bảng của một công việc (xem {@link WorkReportTaskBoard}): cards gồm việc cha + việc con; việc cha ghim đầu cột của nó. */
    public List<BoardColumn> buildTaskBoard(WorkReport root, List<WorkReport> cards, LocalDate today,
                                            List<WorkBoardColumn> boardColumns) {
        return layout(cards, "ALL", today, boardColumns, root.getId());
    }

    private List<BoardColumn> layout(List<WorkReport> reports, String dateFilter, LocalDate today,
                                     List<WorkBoardColumn> boardColumns, Long pinnedId) {
        List<WorkBoardColumn> cols = new ArrayList<>(boardColumns == null || boardColumns.isEmpty() ? DEFAULT_COLUMNS : boardColumns);
        // Trạng thái nào không còn cột (vd 2 người xoá cùng lúc) thì thêm cột mặc định — thẻ không được biến mất
        for (WorkBoardColumn d : DEFAULT_COLUMNS) {
            if (cols.stream().noneMatch(c -> !c.isReview() && d.getStatus().equals(c.getStatus()))) cols.add(d);
        }
        cols.sort(Comparator.comparing(WorkBoardColumn::isReview)); // ô đánh giá luôn đứng sau các cột làm việc (sort ổn định)
        Map<Long, WorkBoardColumn> byId = new HashMap<>();
        Map<String, WorkBoardColumn> firstOfStatus = new HashMap<>();
        Map<WorkBoardColumn, List<WorkReport>> buckets = new IdentityHashMap<>();
        for (WorkBoardColumn c : cols) {
            if (c.getId() != null) byId.put(c.getId(), c);
            if (!c.isReview()) firstOfStatus.putIfAbsent(c.getStatus(), c); // việc mới xong không tự rơi vào ô đánh giá
            buckets.put(c, new ArrayList<>());
        }
        for (WorkReport r : reports) {
            String st = normalizedStatus(r);
            WorkBoardColumn home = byId.get(r.getBoardColumnId());
            if (home == null || !st.equals(home.getStatus())) home = firstOfStatus.get(st);
            if (home == null) continue;
            if ("COMPLETED".equals(st) && !inDateFilter(completedMoment(r), dateFilter, today)) continue;
            buckets.get(home).add(r);
        }
        List<BoardColumn> columns = new ArrayList<>();
        for (WorkBoardColumn c : cols) {
            boolean completedCol = "COMPLETED".equals(c.getStatus());
            Comparator<WorkReport> auto = completedCol ? Comparator.comparing(
                    WorkReportBoardAndCalendarViewBuilder::completedMoment, Comparator.nullsLast(Comparator.reverseOrder()))
                    : openCardOrder();
            List<WorkReport> cards = buckets.get(c);
            cards.sort(Comparator.comparing((WorkReport r) -> pinnedId == null || !pinnedId.equals(r.getId()))
                    .thenComparing(r -> manualPosition(r, c), Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(auto));
            int hidden = 0;
            if (completedCol && cards.size() > MAX_COMPLETED_CARDS) {
                hidden = cards.size() - MAX_COMPLETED_CARDS;
                cards = new ArrayList<>(cards.subList(0, MAX_COMPLETED_CARDS));
            }
            columns.add(new BoardColumn(c, cards, hidden));
        }
        return columns;
    }

    /**
     * Vị trí sắp tay chỉ có nghĩa khi thẻ đang nằm đúng cột đã lưu. Cột Hoàn thành luôn xếp theo mốc hoàn thành
     * (mới nhất lên đầu): nếu giữ thứ tự tay, việc vừa xong (chưa có vị trí) bị đẩy xuống cuối và bị cắt mất.
     */
    private static Integer manualPosition(WorkReport r, WorkBoardColumn c) {
        if ("COMPLETED".equals(c.getStatus())) return null;
        return c.getId() != null && c.getId().equals(r.getBoardColumnId()) ? r.getBoardPosition() : null;
    }

    /** Tiến độ việc con (báo cáo con) theo id báo cáo cha — 1 lượt duyệt, không truy vấn thêm. */
    public Map<Long, Tally> childTallies(List<WorkReport> scopedReports) {
        Map<Long, Tally> map = new HashMap<>();
        for (WorkReport r : scopedReports) {
            if (r.getParentId() != null && r.getParentId() > 0) {
                map.computeIfAbsent(r.getParentId(), k -> new Tally()).add("COMPLETED".equals(normalizedStatus(r)));
            }
        }
        return map;
    }

    /** Tiến độ checklist theo id báo cáo — dữ liệu lấy sẵn bằng 1 query batch ở service. */
    public Map<Long, Tally> checklistTallies(Map<Long, List<WorkSubTask>> subTasksByReport) {
        Map<Long, Tally> map = new HashMap<>();
        subTasksByReport.forEach((id, items) -> {
            Tally t = new Tally();
            items.forEach(s -> t.add(Boolean.TRUE.equals(s.getCompleted())));
            map.put(id, t);
        });
        return map;
    }

    /**
     * Sự kiện cho FullCalendar: mỗi báo cáo (cả cha lẫn con) có hạn chót hoặc ngày bắt đầu là một sự kiện.
     * Màu theo SLA: quá hạn đỏ, hoàn thành xanh lá, đang làm xanh dương, còn lại xám.
     * Thymeleaf serialize List<Map> thành JSON có escape nên an toàn khi nhúng vào script.
     */
    public List<Map<String, Object>> buildCalendarEvents(List<WorkReport> filtered, java.util.function.Predicate<WorkReport> canChangeDue) {
        DateTimeFormatter iso = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
        List<Map<String, Object>> events = new ArrayList<>();
        for (WorkReport r : filtered) {
            LocalDateTime when = r.getEffectiveDueDate() != null ? r.getEffectiveDueDate() : r.getStartDate();
            if (when == null) continue;
            String sla = r.getSlaStatus();
            String color = "Quá hạn".equals(sla) ? "#dc2626"
                    : "COMPLETED".equals(normalizedStatus(r)) ? "#16a34a"
                    : "PROGRESS".equals(normalizedStatus(r)) ? "#2563eb" : "#64748b";
            boolean child = r.getParentId() != null && r.getParentId() > 0;
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("id", String.valueOf(r.getId()));
            e.put("title", (child ? "↳ " : "") + Objects.toString(r.getTaskTitle(), "Nhiệm vụ"));
            e.put("start", when.format(iso));
            e.put("allDay", r.getEffectiveDueDate() == null);
            // Chỉ cho kéo đổi ngày khi sự kiện đang nằm ở hạn chót RIÊNG của việc: việc con ăn theo hạn
            // của việc cha (effectiveDueDate) và việc chỉ có ngày bắt đầu thì kéo cũng không đổi được gì.
            e.put("editable", r.getDueDate() != null && r.getParentDueDate() == null && canChangeDue.test(r));
            e.put("backgroundColor", color);
            e.put("borderColor", color);
            e.put("extendedProps", Map.of(
                    "project", Objects.toString(r.getProjectName(), ""),
                    "assignee", Objects.toString(r.getAssignee(), ""),
                    "progress", r.getProgressPercentage() != null ? r.getProgressPercentage() : 0,
                    "sla", sla));
            events.add(e);
        }
        return events;
    }

    static String normalizedStatus(WorkReport r) {
        String s = r.getStatus() == null ? "PLANNING" : r.getStatus().trim().toUpperCase();
        // Trạng thái lạ/cũ (vd TESTING) vẫn là việc đang dở → xếp vào cột Đang thực hiện thay vì biến mất.
        return ("PLANNING".equals(s) || "COMPLETED".equals(s)) ? s : "PROGRESS";
    }

    /** Thẻ chưa xong: gấp trước (ưu tiên cao → hạn gần), thẻ không hạn xuống cuối. */
    private static Comparator<WorkReport> openCardOrder() {
        return Comparator.<WorkReport, Integer>comparing(r -> PRIORITY_RANK.getOrDefault(
                        r.getPriority() == null ? "NORMAL" : r.getPriority().toUpperCase(), 2))
                .thenComparing(WorkReport::getEffectiveDueDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(WorkReport::getId, Comparator.reverseOrder());
    }

    private static LocalDateTime completedMoment(WorkReport r) {
        return r.getCompletedAt() != null ? r.getCompletedAt() : r.getUpdatedAt();
    }

    /** Cùng luật bộ lọc ngày với trang danh sách (TODAY / YESTERDAY / WEEK / ALL). */
    private static boolean inDateFilter(LocalDateTime dt, String dateFilter, LocalDate today) {
        if (dateFilter == null || dateFilter.isEmpty() || "ALL".equalsIgnoreCase(dateFilter) || dt == null) return true;
        LocalDate d = dt.toLocalDate();
        if ("TODAY".equalsIgnoreCase(dateFilter)) return d.isEqual(today);
        if ("YESTERDAY".equalsIgnoreCase(dateFilter)) return d.isEqual(today.minusDays(1));
        if ("WEEK".equalsIgnoreCase(dateFilter)) return !d.isBefore(today.minusDays(7));
        return true;
    }
}

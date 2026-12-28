package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit test thuần (không Spring) cho dữ liệu chế độ Bảng / Lịch kiểu Trello. */
class WorkReportBoardAndCalendarViewBuilderTest {

    private final WorkReportBoardAndCalendarViewBuilder builder = new WorkReportBoardAndCalendarViewBuilder();
    private final LocalDate today = LocalDate.of(2026, 12, 7);

    private WorkReport report(long id, String status, String priority, LocalDateTime due) {
        WorkReport r = new WorkReport();
        r.setId(id);
        r.setTaskTitle("Việc " + id);
        r.setProjectName("Helpdesk");
        r.setAssignee("tin");
        r.setStatus(status);
        r.setPriority(priority);
        r.setDueDate(due);
        r.setProgressPercentage("COMPLETED".equals(status) ? 100 : 30);
        r.setCreatedAt(today.minusDays(30).atStartOfDay());
        r.setUpdatedAt(today.minusDays(30).atStartOfDay());
        return r;
    }

    private List<Long> ids(WorkReportBoardAndCalendarViewBuilder.BoardColumn col) {
        return col.getCards().stream().map(WorkReport::getId).collect(Collectors.toList());
    }

    @Test
    void boardHasThreeColumnsInWorkflowOrder() {
        List<WorkReportBoardAndCalendarViewBuilder.BoardColumn> cols = builder.buildBoard(List.of(), "WEEK", today);
        assertThat(cols).extracting(WorkReportBoardAndCalendarViewBuilder.BoardColumn::getStatus)
                .containsExactly("PLANNING", "PROGRESS", "COMPLETED");
    }

    @Test
    void openCardsIgnoreDateFilterButOldCompletedCardsAreHidden() {
        WorkReport oldOpen = report(1, "PROGRESS", "NORMAL", null);          // tạo 30 ngày trước, vẫn đang làm
        WorkReport oldDone = report(2, "COMPLETED", "NORMAL", null);
        oldDone.setCompletedAt(today.minusDays(20).atStartOfDay());           // xong từ 20 ngày trước
        WorkReport recentDone = report(3, "COMPLETED", "NORMAL", null);
        recentDone.setCompletedAt(today.minusDays(1).atStartOfDay());

        List<WorkReportBoardAndCalendarViewBuilder.BoardColumn> cols =
                builder.buildBoard(List.of(oldOpen, oldDone, recentDone), "WEEK", today);

        assertThat(ids(cols.get(1))).containsExactly(1L);
        assertThat(ids(cols.get(2))).containsExactly(3L);
    }

    @Test
    void childReportsAreNotCardsAndUnknownStatusFallsIntoInProgress() {
        WorkReport parent = report(10, "TESTING", "NORMAL", null);
        WorkReport child = report(11, "PLANNING", "NORMAL", null);
        child.setParentId(10L);

        List<WorkReportBoardAndCalendarViewBuilder.BoardColumn> cols = builder.buildBoard(List.of(parent, child), "ALL", today);

        assertThat(ids(cols.get(0))).isEmpty();
        assertThat(ids(cols.get(1))).containsExactly(10L);
        assertThat(builder.childTallies(List.of(parent, child)).get(10L).getTotal()).isEqualTo(1);
    }

    @Test
    void openCardsSortedByPriorityThenDueDate() {
        LocalDateTime soon = today.plusDays(1).atStartOfDay();
        LocalDateTime later = today.plusDays(5).atStartOfDay();
        List<WorkReport> input = List.of(
                report(1, "PLANNING", "LOW", soon),
                report(2, "PLANNING", "URGENT", later),
                report(3, "PLANNING", "NORMAL", later),
                report(4, "PLANNING", "NORMAL", soon));

        assertThat(ids(builder.buildBoard(input, "ALL", today).get(0))).containsExactly(2L, 4L, 3L, 1L);
    }

    @Test
    void completedColumnIsCappedAndReportsHiddenCount() {
        List<WorkReport> input = new ArrayList<>();
        int total = WorkReportBoardAndCalendarViewBuilder.MAX_COMPLETED_CARDS + 5;
        for (int i = 0; i < total; i++) {
            WorkReport r = report(100 + i, "COMPLETED", "NORMAL", null);
            r.setCompletedAt(today.atStartOfDay().minusMinutes(i));
            input.add(r);
        }
        WorkReportBoardAndCalendarViewBuilder.BoardColumn done = builder.buildBoard(input, "ALL", today).get(2);

        assertThat(done.getCards()).hasSize(WorkReportBoardAndCalendarViewBuilder.MAX_COMPLETED_CARDS);
        assertThat(done.getHiddenCount()).isEqualTo(5);
        assertThat(done.getCards().get(0).getId()).isEqualTo(100L); // mới hoàn thành nhất đứng đầu
    }

    @Test
    void customColumnsPlaceCardsByStoredColumnAndFallBackToFirstColumnOfStatus() {
        List<WorkBoardColumn> cols = List.of(
                new WorkBoardColumn(1L, "Cần làm", "PLANNING", 0),
                new WorkBoardColumn(2L, "Đang làm", "PROGRESS", 1),
                new WorkBoardColumn(3L, "Chờ duyệt", "PROGRESS", 2),
                new WorkBoardColumn(4L, "Xong", "COMPLETED", 3));
        WorkReport inReview = report(1, "PROGRESS", "NORMAL", null);
        inReview.setBoardColumnId(3L);
        WorkReport fresh = report(2, "PROGRESS", "NORMAL", null);          // chưa kéo lần nào
        WorkReport reopened = report(3, "PLANNING", "NORMAL", null);
        reopened.setBoardColumnId(4L);                                      // từng ở cột Xong, bị mở lại nơi khác
        WorkReport deletedCol = report(4, "PROGRESS", "NORMAL", null);
        deletedCol.setBoardColumnId(99L);                                   // cột đã bị xoá

        List<WorkReportBoardAndCalendarViewBuilder.BoardColumn> board =
                builder.buildBoard(List.of(inReview, fresh, reopened, deletedCol), "ALL", today, cols);

        assertThat(board).extracting(WorkReportBoardAndCalendarViewBuilder.BoardColumn::getLabel)
                .containsExactly("Cần làm", "Đang làm", "Chờ duyệt", "Xong");
        assertThat(ids(board.get(0))).containsExactly(3L);
        assertThat(ids(board.get(1))).containsExactlyInAnyOrder(2L, 4L);
        assertThat(ids(board.get(2))).containsExactly(1L);
        assertThat(ids(board.get(3))).isEmpty();
    }

    @Test
    void manualPositionWinsOverAutomaticOrderOnlyInsideItsOwnColumn() {
        List<WorkBoardColumn> cols = List.of(new WorkBoardColumn(1L, "Cần làm", "PLANNING", 0),
                new WorkBoardColumn(2L, "Đang làm", "PROGRESS", 1), new WorkBoardColumn(3L, "Xong", "COMPLETED", 2));
        WorkReport urgent = report(1, "PLANNING", "URGENT", null);          // tự động sẽ đứng đầu
        WorkReport low = report(2, "PLANNING", "LOW", null);
        low.setBoardColumnId(1L);
        low.setBoardPosition(0);                                            // người dùng kéo lên đầu
        WorkReport normal = report(3, "PLANNING", "NORMAL", null);
        normal.setBoardColumnId(1L);
        normal.setBoardPosition(1);

        assertThat(ids(builder.buildBoard(List.of(urgent, low, normal), "ALL", today, cols).get(0)))
                .containsExactly(2L, 3L, 1L);
    }

    @Test
    void completedColumnIgnoresManualOrderSoNewestCompletionStaysOnTop() {
        List<WorkBoardColumn> cols = List.of(new WorkBoardColumn(1L, "Cần làm", "PLANNING", 0),
                new WorkBoardColumn(2L, "Đang làm", "PROGRESS", 1), new WorkBoardColumn(3L, "Xong", "COMPLETED", 2));
        WorkReport pinnedOld = report(1, "COMPLETED", "NORMAL", null);
        pinnedOld.setCompletedAt(today.minusDays(3).atStartOfDay());
        pinnedOld.setBoardColumnId(3L);
        pinnedOld.setBoardPosition(0);                                      // từng được kéo sắp trong cột Xong
        WorkReport justDone = report(2, "COMPLETED", "NORMAL", null);       // vừa xong ở nơi khác, chưa có vị trí
        justDone.setCompletedAt(today.atStartOfDay());

        assertThat(ids(builder.buildBoard(List.of(pinnedOld, justDone), "ALL", today, cols).get(2)))
                .containsExactly(2L, 1L);
    }

    @Test
    void statusWithoutAnyColumnFallsBackToDefaultColumnInsteadOfLosingCards() {
        List<WorkBoardColumn> cols = List.of(new WorkBoardColumn(2L, "Đang làm", "PROGRESS", 0),
                new WorkBoardColumn(3L, "Xong", "COMPLETED", 1));               // không còn cột PLANNING
        WorkReport planned = report(1, "PLANNING", "NORMAL", null);

        List<WorkReportBoardAndCalendarViewBuilder.BoardColumn> board =
                builder.buildBoard(List.of(planned), "ALL", today, cols);

        assertThat(board.stream().filter(c -> "PLANNING".equals(c.getStatus())).flatMap(c -> c.getCards().stream()))
                .extracting(WorkReport::getId).containsExactly(1L);
    }

    @Test
    void calendarEventsUseDueDateAndOnlyOwnDeadlinesAreDraggable() {
        // Màu SLA tính theo giờ thật nên hạn phải nằm trong tương lai so với hôm nay thật, không dùng ngày cố định
        LocalDateTime due = LocalDate.now().plusDays(3).atTime(17, 0);
        WorkReport own = report(1, "PROGRESS", "NORMAL", due);
        WorkReport inherits = report(2, "PLANNING", "NORMAL", null);
        inherits.setParentId(1L);
        inherits.setParentDueDate(due);
        WorkReport noDate = report(3, "PLANNING", "NORMAL", null);

        List<Map<String, Object>> events = builder.buildCalendarEvents(List.of(own, inherits, noDate), r -> true);

        assertThat(events).hasSize(2);
        assertThat(events.get(0)).containsEntry("start", due.toLocalDate() + "T17:00:00").containsEntry("editable", true)
                .containsEntry("backgroundColor", "#2563eb");
        assertThat(events.get(1)).containsEntry("editable", false);
        assertThat((String) events.get(1).get("title")).startsWith("↳ ");
    }

    @Test
    void overdueEventIsRed() {
        WorkReport late = report(1, "PROGRESS", "NORMAL", LocalDateTime.now().minusDays(2));
        assertThat(builder.buildCalendarEvents(List.of(late), r -> true).get(0)).containsEntry("backgroundColor", "#dc2626");
    }
}

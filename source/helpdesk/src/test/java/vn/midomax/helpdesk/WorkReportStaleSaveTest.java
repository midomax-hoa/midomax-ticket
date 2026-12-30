package vn.midomax.helpdesk;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Người A đang giữ bản cũ của một việc thì người B đổi tên dự án / xếp sprint: A lưu sau không được đè lại.
 * Giao dịch thật (không bọc @Transactional) nên tự dọn dữ liệu.
 */
@SpringBootTest
class WorkReportStaleSaveTest {

    private static final Long SPRINT = 987_654L;

    @Autowired private WorkReportRepository reports;
    @Autowired private PlatformTransactionManager txManager;

    private TransactionTemplate tx, otherUser;
    private Long id;

    @BeforeEach
    void setUp() {
        tx = new TransactionTemplate(txManager);
        otherUser = new TransactionTemplate(txManager);
        otherUser.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        WorkReport r = new WorkReport();
        r.setTaskTitle("Zu việc");
        r.setProjectName("Zu Tên cũ");
        r.setAssignee("zuan");
        r.setCreatedBy("zuan");
        r.setStatus("PROGRESS");
        r.setBoardColumnId(5L);
        r.setBoardPosition(3);
        id = reports.save(r).getId();
    }

    @AfterEach
    void cleanUp() {
        reports.deleteById(id);
    }

    private WorkReport saved() {
        return reports.findById(id).orElseThrow();
    }

    /** Nạp việc, để người khác đổi tên dự án và sprint, rồi mới sửa và lưu bản đã nạp. */
    private void editStale(Consumer<WorkReport> change) {
        tx.executeWithoutResult(s -> {
            WorkReport stale = saved();
            otherUser.executeWithoutResult(o -> {
                reports.renameProject(List.of(id), "Zu Tên mới");
                reports.setSprint(List.of(id), SPRINT);
            });
            assertThat(stale.getProjectName()).isEqualTo("Zu Tên cũ");
            change.accept(stale);
            reports.save(stale);
        });
    }

    @Test
    void staleSaveKeepsRenameAndSprintButStoresComputedFields() {
        LocalDateTime before = saved().getUpdatedAt();
        editStale(r -> {
            r.setStatus("COMPLETED");
            r.setProgressPercentage(100);
        });
        WorkReport r = saved();
        assertThat(r).extracting(WorkReport::getProjectName, WorkReport::getSprintId, WorkReport::getStatus)
                .containsExactly("Zu Tên mới", SPRINT, "COMPLETED");
        // Các mục do @PreUpdate tự đặt vẫn được ghi
        assertThat(r.getCompletedAt()).isNotNull();
        assertThat(r.getBoardColumnId()).isNull();
        assertThat(r.getBoardPosition()).isNull();
        assertThat(r.getUpdatedAt()).isAfter(before);
    }

    @Test
    void leavingProjectOrGoingToBacklogStillClearsSprint() {
        for (Consumer<WorkReport> change : List.<Consumer<WorkReport>>of(r -> r.setProjectName("Zu Khác"), r -> r.setStatus("BACKLOG"))) {
            otherUser.executeWithoutResult(o -> reports.setSprint(List.of(id), SPRINT));
            tx.executeWithoutResult(s -> change.accept(saved()));
            assertThat(saved().getSprintId()).isNull();
        }
    }

    /** Hai người lưu cùng lúc: việc về Backlog mà sprint còn sót trong DB thì lúc rời Backlog cũng được dọn. */
    @Test
    void sprintLeftOnBacklogTaskIsDroppedWhenItComesBack() {
        editStale(r -> r.setStatus("BACKLOG"));
        tx.executeWithoutResult(s -> saved().setStatus("PLANNING"));
        assertThat(saved().getSprintId()).isNull();
    }
}

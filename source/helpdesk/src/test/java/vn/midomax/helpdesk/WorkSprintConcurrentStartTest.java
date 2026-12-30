package vn.midomax.helpdesk;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Hai người thao tác sprint cùng lúc (bắt đầu hai sprint, đóng sprint lúc việc đang được hoàn thành): giao dịch thật (không bọc @Transactional) nên tự dọn dữ liệu. */
@SpringBootTest
class WorkSprintConcurrentStartTest {

    @Autowired private WorkSprintService sprints;
    @Autowired private WorkSprintNotesService notes;
    @Autowired private WorkDailyNoteService dailyNotes;
    @Autowired private WorkDailyNoteRepository dailyRepo;
    @Autowired private WorkSprintRepository sprintRepo;
    @Autowired private WorkProjectRepository projectRepo;
    @Autowired private WorkProjectMemberRepository memberRepo;
    @Autowired private WorkReportRepository reportRepo;
    @Autowired private PlatformTransactionManager txManager;

    private Long id;

    @BeforeEach
    void setUp() {
        WorkProject p = new WorkProject();
        p.setName("Zc Dự án " + System.nanoTime());
        id = projectRepo.save(p).getId();
        memberRepo.save(new WorkProjectMember(id, "zcpo", WorkProjectRole.PO));
    }

    @AfterEach
    void cleanUp() {
        String key = projectRepo.findById(id).orElseThrow().getNameKey();
        reportRepo.deleteAll(reportRepo.findAll().stream().filter(r -> WorkProject.keyOf(r.getProjectName()).equals(key)).toList());
        sprintRepo.deleteAll(sprintRepo.findByProjectIdOrderByIdAsc(id));
        dailyRepo.deleteAll(dailyRepo.findByProjectIdAndNoteDate(id, LocalDate.now()));
        memberRepo.deleteAll(memberRepo.findByProjectIdOrderByIdAsc(id));
        projectRepo.deleteById(id);
    }

    @Test
    void onlyOneSprintStarts() throws Exception {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            ids.add(sprints.create(id, new WorkSprintService.Form("Zc " + i, null, LocalDate.now(), LocalDate.now()), "zcpo").getId());
        }
        ExecutorService pool = Executors.newFixedThreadPool(ids.size());
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Boolean>> results = new ArrayList<>();
            for (Long sprintId : ids) {
                results.add(pool.submit(() -> {
                    go.await();
                    try {
                        sprints.start(id, sprintId, "zcpo");
                        return true;
                    } catch (IllegalStateException refused) {
                        return false;
                    }
                }));
            }
            go.countDown();
            int started = 0;
            for (Future<Boolean> f : results) if (f.get()) started++;
            assertThat(started).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(sprintRepo.findByProjectIdOrderByIdAsc(id)).filteredOn(s -> WorkSprint.ACTIVE.equals(s.getStatus())).hasSize(1);
    }

    /** Đóng sprint đúng lúc một việc đang được lưu Hoàn thành: phải chờ rồi tính việc đó là xong, không chuyển nó đi. */
    @Test
    void closingWaitsForTaskBeingCompleted() throws Exception {
        LocalDate today = LocalDate.now();
        Long sprint = sprints.create(id, new WorkSprintService.Form("Zc", null, today, today), "zcpo").getId();
        WorkReport task = new WorkReport();
        task.setTaskTitle("Zc việc");
        task.setProjectName(projectRepo.findById(id).orElseThrow().getName());
        task.setAssignee("zcpo");
        task.setCreatedBy("zcpo");
        task.setStatus("PROGRESS");
        task.setSprintId(sprint);
        Long taskId = reportRepo.save(task).getId();
        sprints.start(id, sprint, "zcpo");

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Integer> closing = new TransactionTemplate(txManager).execute(tx -> {
                WorkReport t = reportRepo.findById(taskId).orElseThrow();
                t.setStatus("COMPLETED");
                t.setProgressPercentage(100);
                reportRepo.saveAndFlush(t); // chưa commit: đang giữ khoá dòng
                Future<Integer> f = pool.submit(() -> sprints.close(id, sprint, WorkSprintService.TO_NONE, "zcpo"));
                assertThatThrownBy(() -> f.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
                return f;
            });
            assertThat(closing.get(20, TimeUnit.SECONDS)).isZero();
        } finally {
            pool.shutdownNow();
        }
        assertThat(sprintRepo.findById(sprint).orElseThrow()).extracting(WorkSprint::getStatus, WorkSprint::getClosedDone, WorkSprint::getClosedTotal)
                .containsExactly(WorkSprint.CLOSED, 1, 1);
        assertThat(reportRepo.findById(taskId).orElseThrow().getSprintId()).isEqualTo(sprint);
    }

    /** Một người bấm lưu daily ở hai tab cùng lúc: lần sau chờ lần trước, chỉ có một dòng, không lỗi khoá duy nhất. */
    @Test
    void twoDailySavesAtOnceKeepOneRow() throws Exception {
        LocalDate today = LocalDate.now();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<?> second = new TransactionTemplate(txManager).execute(tx -> {
                dailyNotes.save(id, new WorkDailyNoteService.Form(today, "Zc một", null, null), "zcpo"); // chưa commit
                Future<?> f = pool.submit(() -> dailyNotes.save(id, new WorkDailyNoteService.Form(today, "Zc hai", null, null), "zcpo"));
                assertThatThrownBy(() -> f.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
                return f;
            });
            second.get(20, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertThat(dailyRepo.findByProjectIdAndNoteDate(id, today)).singleElement()
                .extracting(WorkDailyNote::getDone).isEqualTo("Zc hai");
    }

    /** Lưu biên bản đúng lúc người khác đang đóng sprint: phải chờ, và không đưa sprint về đang chạy. */
    @Test
    void savingNotesWaitsForClosingAndKeepsItsResult() throws Exception {
        LocalDate today = LocalDate.now();
        Long sprint = sprints.create(id, new WorkSprintService.Form("Zc", null, today, today), "zcpo").getId();
        sprints.start(id, sprint, "zcpo");

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<WorkSprint> saving = new TransactionTemplate(txManager).execute(tx -> {
                sprints.close(id, sprint, null, "zcpo"); // chưa commit: đang giữ khoá dự án
                Future<WorkSprint> f = pool.submit(() -> notes.save(id, sprint, 0,
                        new WorkSprintNotesService.Form("Zc biên bản", null, null, null), "zcpo"));
                assertThatThrownBy(() -> f.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
                return f;
            });
            saving.get(20, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertThat(sprintRepo.findById(sprint).orElseThrow())
                .extracting(WorkSprint::getStatus, WorkSprint::getClosedTotal, WorkSprint::getReviewNote)
                .containsExactly(WorkSprint.CLOSED, 0, "Zc biên bản");
    }
}

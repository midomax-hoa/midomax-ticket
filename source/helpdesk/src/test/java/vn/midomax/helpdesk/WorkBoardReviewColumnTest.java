package vn.midomax.helpdesk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Ô đánh giá trên Bảng: việc đã hoàn thành kéo vào để nhìn lại ("Tốt", "Cần xem xét"), chỉ người tạo việc / Admin đánh giá. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkBoardReviewColumnTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository workReportRepository;
    @Autowired private WorkBoardColumnRepository columnRepository;
    @Autowired private WorkReportService workReportService;
    @Autowired private WorkReportBoardAndCalendarViewBuilder boardBuilder;
    @Autowired private EntityManager em;
    private final ObjectMapper json = new ObjectMapper();

    /** Đăng nhập với handle = phần trước @ của email; role "IT" = người dùng thường của phân hệ, "ADMIN" = quản trị hệ thống. */
    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder req, String handle, String role) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", handle, "name", handle, "email", handle + "@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_" + role)), token, "name")));
    }

    private JsonNode call(MockHttpServletRequestBuilder req, String handle, String role, int expected) throws Exception {
        String body = mockMvc.perform(as(req, handle, role)).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private long reviewBox(String name) throws Exception {
        // status gửi lên bị bỏ qua: ô đánh giá luôn là COMPLETED
        JsonNode c = call(post("/work-reports/board/columns").param("name", name).param("review", "true").param("status", "PROGRESS"),
                "nguoitao", "IT", 200);
        assertThat(c.get("review").asBoolean()).isTrue();
        assertThat(c.get("columnStatus").asText()).isEqualTo("COMPLETED");
        return c.get("id").asLong();
    }

    private WorkReport saved(String title, String status) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName("Dự án Đánh giá");
        r.setAssignee("nguoilam");
        r.setCreatedBy("nguoitao");
        r.setStatus(status);
        r.setProgressPercentage("COMPLETED".equals(status) ? 100 : 30);
        return workReportRepository.save(r);
    }

    private MockHttpServletRequestBuilder move(WorkReport card, long columnId) {
        return post("/work-reports/board/move").param("id", String.valueOf(card.getId())).param("columnId", String.valueOf(columnId));
    }

    private Long columnOf(WorkReport card) {
        em.flush();
        em.clear();
        return workReportRepository.findById(card.getId()).orElseThrow().getBoardColumnId();
    }

    private long firstDoneColumn() {
        return columnRepository.findAllByOrderByPositionAscIdAsc().stream()
                .filter(c -> "COMPLETED".equals(c.getStatus()) && !c.isReview()).findFirst().orElseThrow().getId();
    }

    @Test
    void creatorEvaluatesCompletedTaskAndLabelShowsEverywhere() throws Exception {
        long good = reviewBox("Tốt ZQ9");
        WorkReport done = saved("Việc đã xong chờ đánh giá", "COMPLETED");

        call(move(done, good), "nguoitao", "IT", 200);
        assertThat(columnOf(done)).isEqualTo(good);
        WorkReport after = workReportRepository.findById(done.getId()).orElseThrow();
        assertThat(after.getStatus()).isEqualTo("COMPLETED"); // đánh giá không đổi trạng thái / tiến độ
        assertThat(after.getProgressPercentage()).isEqualTo(100);

        assertThat(call(get("/work-reports/detail/" + done.getId()), "nguoitao", "IT", 200).get("reviewLabel").asText()).isEqualTo("Tốt ZQ9");

        String board = mockMvc.perform(as(get("/work-reports").param("view", "board"), "nguoitao", "IT"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(board).contains("Thêm ô đánh giá", "data-review=\"1\"").doesNotContain("wr-review-sep");
        // một hàng liền: cột làm việc trước, ô đánh giá sau, hai nút thêm ở cuối
        int doneAt = board.indexOf("data-col-id=\"" + firstDoneColumn() + "\""), goodAt = board.indexOf("data-col-id=\"" + good + "\"");
        assertThat(doneAt).isPositive().isLessThan(goodAt);
        assertThat(board.indexOf("wr-col-new-stack")).isGreaterThan(goodAt);

        String list = mockMvc.perform(as(get("/work-reports").param("view", "list"), "nguoitao", "IT"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(list).contains("<span>Tốt ZQ9</span>"); // nhãn đánh giá trên dòng việc
    }

    @Test
    void onlyCreatorOrAdminMayEvaluateOrChangeEvaluation() throws Exception {
        long good = reviewBox("Tốt");
        long recheck = reviewBox("Cần xem xét");
        WorkReport done = saved("Việc của người làm", "COMPLETED");

        // Người được giao (không phải người tạo) không tự đánh giá việc của mình
        assertThat(call(move(done, good), "nguoilam", "IT", 403).get("message").asText()).contains("người tạo việc");
        assertThat(columnOf(done)).isNull();

        call(move(done, good), "nguoitao", "IT", 200);
        // ...và cũng không đổi ô / rút việc ra khỏi ô đánh giá
        call(move(done, recheck), "nguoilam", "IT", 403);
        call(move(done, firstDoneColumn()), "nguoilam", "IT", 403);
        assertThat(columnOf(done)).isEqualTo(good);

        // Người tạo đổi ô rồi rút ra về cột Hoàn thành
        call(move(done, recheck), "nguoitao", "IT", 200);
        assertThat(columnOf(done)).isEqualTo(recheck);
        call(move(done, firstDoneColumn()), "nguoitao", "IT", 200);
        assertThat(columnOf(done)).isEqualTo(firstDoneColumn());

        // Admin hệ thống đánh giá được việc mình thấy dù không phải người tạo (việc không liên quan thì Admin cũng không thấy)
        WorkReport adminTask = saved("Việc giao cho quản trị", "COMPLETED");
        adminTask.setAssignee("quantri");
        workReportRepository.saveAndFlush(adminTask);
        call(move(adminTask, good), "quantri", "ADMIN", 200);
        assertThat(columnOf(adminTask)).isEqualTo(good);
        call(move(done, good), "quantri", "ADMIN", 403); // việc không liên quan: bị chặn từ luật xem chung
    }

    @Test
    void orderListCannotSmuggleOtherCardsIntoOrOutOfReviewBox() throws Exception {
        long good = reviewBox("Tốt");
        WorkReport mine = saved("Việc được đánh giá", "COMPLETED");
        WorkReport other = saved("Việc đi kèm trong order", "COMPLETED");

        call(move(mine, good).param("order", mine.getId() + "," + other.getId()), "nguoitao", "IT", 200);
        assertThat(columnOf(mine)).isEqualTo(good);
        assertThat(columnOf(other)).isNull(); // chỉ đúng thẻ vừa kéo được đánh giá

        // Người làm sắp lại cột Hoàn thành, gửi kèm id việc đang nằm trong ô đánh giá → việc đó không bị kéo ra
        call(move(other, firstDoneColumn()).param("order", other.getId() + "," + mine.getId()), "nguoilam", "IT", 200);
        assertThat(columnOf(mine)).isEqualTo(good);
    }

    @Test
    void unfinishedTaskIsRejectedAndReopenedTaskLosesEvaluation() throws Exception {
        long good = reviewBox("Tốt");
        WorkReport doing = saved("Việc còn đang làm", "PROGRESS");
        assertThat(call(move(doing, good), "nguoitao", "IT", 409).get("message").asText()).contains("đã hoàn thành");

        WorkReport done = saved("Việc sẽ bị mở lại", "COMPLETED");
        call(move(done, good), "nguoitao", "IT", 200);
        assertThat(columnOf(done)).isEqualTo(good);

        // Mở lại (qua đúng đường người dùng bấm) rồi hoàn thành lần nữa: việc về cột Hoàn thành, không tự quay lại ô đánh giá cũ
        inline(done, "PROGRESS");
        assertThat(columnOf(done)).isNull();
        assertThat(call(get("/work-reports/detail/" + done.getId()), "nguoitao", "IT", 200).get("reviewLabel").isNull()).isTrue();
        inline(done, "COMPLETED");
        assertThat(columnOf(done)).isNull();
        assertThat(workReportRepository.findById(done.getId()).orElseThrow().getStatus()).isEqualTo("COMPLETED");
    }

    private void inline(WorkReport card, String status) throws Exception {
        em.flush();
        em.clear();
        String res = mockMvc.perform(as(post("/work-reports/update-inline").param("id", String.valueOf(card.getId())).param("status", status),
                "nguoitao", "IT")).andReturn().getResponse().getContentAsString();
        assertThat(res).isEqualTo("success");
    }

    @Test
    void onlyBoxCreatorOrAdminMayRenameOrDeleteReviewBoxAndQuickCreateCannotLandInIt() throws Exception {
        long good = reviewBox("Tốt");
        WorkReport done = saved("Việc đã được đánh giá", "COMPLETED");
        call(move(done, good), "nguoitao", "IT", 200);

        // Tên ô = nhãn đánh giá của mọi việc trong ô: người khác (kể cả ROLE_IT) không đổi tên / xoá được
        assertThat(call(post("/work-reports/board/columns/" + good + "/rename").param("name", "Kém"), "nguoilam", "IT", 403)
                .get("message").asText()).contains("người tạo ô đánh giá");
        call(post("/work-reports/board/columns/" + good + "/delete"), "nguoilam", "IT", 403);
        assertThat(columnRepository.findById(good).orElseThrow().getName()).isEqualTo("Tốt");
        assertThat(columnOf(done)).isEqualTo(good);

        call(post("/work-reports/board/columns/" + good + "/rename").param("name", "Rất tốt"), "nguoitao", "IT", 200);
        call(post("/work-reports/board/columns/" + good + "/rename").param("name", "Xuất sắc"), "quantri", "ADMIN", 200);
        assertThat(columnRepository.findById(good).orElseThrow().getName()).isEqualTo("Xuất sắc");

        // Ô đã chứa đánh giá của việc do NGƯỜI KHÁC tạo: người tạo ô không còn tự đổi tên / xoá, chỉ Admin
        WorkReport others = saved("Việc của người khác đã đánh giá", "COMPLETED");
        others.setCreatedBy("Nguoikhac");
        workReportRepository.save(others);
        call(move(others, good), "nguoikhac", "IT", 200);
        assertThat(call(post("/work-reports/board/columns/" + good + "/rename").param("name", "Kém"), "nguoitao", "IT", 403)
                .get("message").asText()).contains("người khác");
        call(post("/work-reports/board/columns/" + good + "/delete"), "nguoitao", "IT", 403);
        assertThat(columnOf(others)).isEqualTo(good);
        call(post("/work-reports/board/columns/" + good + "/rename").param("name", "Tốt"), "quantri", "ADMIN", 200);

        // Thêm thẻ nhanh gửi kèm id ô đánh giá: việc vẫn được tạo nhưng không nằm trong ô
        JsonNode res = call(post("/work-reports/api/quick-create").param("taskTitle", "Thẻ cố chui vào ô đánh giá")
                .param("status", "COMPLETED").param("boardColumnId", String.valueOf(good)), "nguoilam", "IT", 200);
        assertThat(workReportRepository.findById(res.get("id").asLong()).orElseThrow().getBoardColumnId()).isNull();
    }

    @Test
    void deleteReviewBoxReturnsTasksAndNewlyCompletedNeverLandInReviewBox() throws Exception {
        long good = reviewBox("Tốt");
        WorkReport done = saved("Việc trong ô bị xoá", "COMPLETED");
        WorkReport fresh = saved("Việc mới hoàn thành", "COMPLETED");
        call(move(done, good), "nguoitao", "IT", 200);

        // Việc mới xong (chưa xếp cột) hiện ở cột Hoàn thành thường, không ở ô đánh giá — kể cả khi ô đánh giá đứng trước
        call(post("/work-reports/board/columns/reorder").param("ids", String.valueOf(good)), "nguoitao", "IT", 200);
        List<WorkBoardColumn> all = columnRepository.findAllByOrderByPositionAscIdAsc();
        assertThat(all.get(0).getId()).isEqualTo(good);
        List<WorkReport> cards = List.of(workReportRepository.findById(done.getId()).orElseThrow(),
                workReportRepository.findById(fresh.getId()).orElseThrow());
        var layout = boardBuilder.buildBoard(cards, "ALL", java.time.LocalDate.now(), all);
        var box = layout.stream().filter(c -> c.getId() != null && c.getId() == good).findFirst().orElseThrow();
        assertThat(box.isReview()).isTrue();
        assertThat(box.getCards()).extracting(WorkReport::getId).containsExactly(done.getId());
        assertThat(layout.get(layout.size() - 1).isReview()).isTrue(); // ô đánh giá đứng cuối
        var freshHome = layout.stream().filter(c -> c.getCards().stream().anyMatch(r -> r.getId().equals(fresh.getId()))).findFirst().orElseThrow();
        assertThat(freshHome.isReview()).isFalse();
        assertThat(freshHome.getId()).isEqualTo(firstDoneColumn());

        // Xoá ô đánh giá luôn được (không vướng luật "còn ít nhất một cột"), việc quay về cột Hoàn thành
        call(post("/work-reports/board/columns/" + good + "/delete"), "nguoitao", "IT", 200);
        assertThat(columnOf(done)).isNull();
        assertThat(workReportService.getReportById(done.getId()).getStatus()).isEqualTo("COMPLETED");
    }

    @Test
    void lastWorkingDoneColumnStaysProtectedEvenWithReviewBoxes() throws Exception {
        reviewBox("Tốt");
        List<WorkBoardColumn> doneCols = columnRepository.findAllByOrderByPositionAscIdAsc().stream()
                .filter(c -> "COMPLETED".equals(c.getStatus()) && !c.isReview()).toList();
        if (doneCols.size() == 1) {
            assertThat(call(post("/work-reports/board/columns/" + doneCols.get(0).getId() + "/delete"), "quantri", "ADMIN", 400)
                    .get("message").asText()).contains("ít nhất một cột");
        }
    }
}

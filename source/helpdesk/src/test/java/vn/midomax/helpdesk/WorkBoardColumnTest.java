package vn.midomax.helpdesk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

/** Bảng công việc kiểu Trello: cột tự đặt tên, kéo thẻ giữa cột, thêm thẻ nhanh vào cột. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkBoardColumnTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository workReportRepository;
    @Autowired private WorkBoardColumnRepository columnRepository;
    private final ObjectMapper json = new ObjectMapper();

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub", "name", "Nguoi Tao", "email", "nguoitao@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), token, "name")));
    }

    private JsonNode call(MockHttpServletRequestBuilder req, int expected) throws Exception {
        String body = mockMvc.perform(asAdmin(req)).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private long createColumn(String name, String status) throws Exception {
        JsonNode c = call(post("/work-reports/board/columns").param("name", name).param("status", status), 200);
        assertThat(c.get("createdBy").asText()).isEqualTo("nguoitao");
        return c.get("id").asLong();
    }

    private WorkReport saved(String title, String status) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName("Dự án Kanban");
        r.setAssignee("nguoitao");
        r.setCreatedBy("nguoitao");
        r.setStatus(status);
        return workReportRepository.save(r);
    }

    @Test
    void addRenameReorderAndRenderCustomColumn() throws Exception {
        long id = createColumn("  Chờ   duyệt ", "PROGRESS");
        assertThat(columnRepository.findById(id).orElseThrow().getName()).isEqualTo("Chờ duyệt");

        call(post("/work-reports/board/columns/" + id + "/rename").param("name", "Chờ sếp duyệt"), 200);
        List<Long> ids = new java.util.ArrayList<>(columnRepository.findAllByOrderByPositionAscIdAsc().stream().map(WorkBoardColumn::getId).toList());
        ids.remove(id);
        ids.add(0, id);
        call(post("/work-reports/board/columns/reorder").param("ids", ids.stream().map(String::valueOf).reduce((a, b) -> a + "," + b).orElse("")), 200);
        assertThat(columnRepository.findAllByOrderByPositionAscIdAsc().get(0).getId()).isEqualTo(id);

        String html = mockMvc.perform(asAdmin(get("/work-reports").param("view", "board")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("data-col-id=\"" + id + "\"", "Chờ sếp duyệt", "wr-col-new", "/js/work-report-board-columns-editor.js");
    }

    @Test
    void invalidColumnsAreRejectedWithReadableMessage() throws Exception {
        assertThat(call(post("/work-reports/board/columns").param("name", "  ").param("status", "PROGRESS"), 400)
                .get("message").asText()).contains("không được để trống");
        call(post("/work-reports/board/columns").param("name", "Lạ").param("status", "TESTING"), 400);
        call(post("/work-reports/board/columns/999999999/rename").param("name", "X"), 404);
    }

    @Test
    void moveCardIntoCustomColumnSavesColumnAndOrder() throws Exception {
        long review = createColumn("Chờ duyệt", "PROGRESS");
        WorkReport a = saved("Thẻ A", "PROGRESS");
        WorkReport b = saved("Thẻ B", "PROGRESS");

        call(post("/work-reports/board/move").param("id", String.valueOf(b.getId())).param("columnId", String.valueOf(review))
                .param("order", b.getId() + "," + a.getId()), 200);

        WorkReport movedB = workReportRepository.findById(b.getId()).orElseThrow();
        WorkReport movedA = workReportRepository.findById(a.getId()).orElseThrow();
        assertThat(movedB.getBoardColumnId()).isEqualTo(review);
        assertThat(movedB.getBoardPosition()).isZero();
        assertThat(movedA.getBoardPosition()).isEqualTo(1);

        // Cột Hoàn thành mà việc còn đang làm → phải đổi trạng thái qua update-inline trước
        long doneCol = columnRepository.findAllByOrderByPositionAscIdAsc().stream()
                .filter(c -> "COMPLETED".equals(c.getStatus())).findFirst().orElseThrow().getId();
        call(post("/work-reports/board/move").param("id", String.valueOf(a.getId())).param("columnId", String.valueOf(doneCol)), 409);
    }

    @Test
    void deleteColumnReturnsCardsAndKeepsLastColumnOfEachStatus() throws Exception {
        long review = createColumn("Chờ duyệt", "PROGRESS");
        WorkReport card = saved("Thẻ trong cột bị xoá", "PROGRESS");
        call(post("/work-reports/board/move").param("id", String.valueOf(card.getId())).param("columnId", String.valueOf(review)), 200);

        call(post("/work-reports/board/columns/" + review + "/delete"), 200);
        assertThat(columnRepository.findById(review)).isEmpty();
        assertThat(workReportRepository.findById(card.getId()).orElseThrow().getBoardColumnId()).isNull();

        long onlyPlanning = columnRepository.findAllByOrderByPositionAscIdAsc().stream()
                .filter(c -> "PLANNING".equals(c.getStatus())).findFirst().orElseThrow().getId();
        if (columnRepository.countByStatus("PLANNING") == 1) {
            assertThat(call(post("/work-reports/board/columns/" + onlyPlanning + "/delete"), 400).get("message").asText())
                    .contains("ít nhất một cột");
        }
    }

    @Test
    void quickAddCardLandsInChosenColumn() throws Exception {
        long review = createColumn("Chờ duyệt", "PROGRESS");
        JsonNode res = call(post("/work-reports/api/quick-create").param("taskTitle", "Thẻ thêm nhanh")
                .param("status", "PROGRESS").param("boardColumnId", String.valueOf(review)), 200);
        WorkReport created = workReportRepository.findById(res.get("id").asLong()).orElseThrow();
        assertThat(created.getBoardColumnId()).isEqualTo(review);
        assertThat(created.getStatus()).isEqualTo("PROGRESS");
    }
}

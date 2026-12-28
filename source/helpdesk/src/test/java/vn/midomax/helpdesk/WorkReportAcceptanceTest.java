package vn.midomax.helpdesk;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** Người được giao nhận việc / từ chối kèm lý do; người giao được báo, việc cũ và việc tự giao không phải nhận. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportAcceptanceTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository repo;
    @Autowired private WorkCommentRepository comments;
    @Autowired private NotificationRepository notifications;

    private MockHttpServletRequestBuilder as(String handle, MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "name", handle, "email", handle + "@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_IT")), token, "name")));
    }

    /** zqsep giao việc qua form tạo thật. */
    private Long give(String assignee) throws Exception {
        mockMvc.perform(as("zqsep", post("/work-reports/create").param("taskTitle", "ZqViec").param("assignee", assignee)));
        return repo.findByAssigneeOrderByUpdatedAtDesc(assignee).get(0).getId();
    }

    private String respond(String who, Long id, boolean accept, String reason) throws Exception {
        return mockMvc.perform(as(who, post("/work-reports/api/" + id + "/respond")
                .param("accept", String.valueOf(accept)).param("reason", reason))).andReturn().getResponse().getContentAsString();
    }

    private String state(Long id) {
        return repo.findById(id).orElseThrow().getAcceptStatus();
    }

    private String bellTitle(String who) {
        return notifications.findTop20ByRecipientInOrderByCreatedAtDesc(List.of(who)).stream()
                .map(Notification::getTitle).findFirst().orElse(null);
    }

    @Test
    void nhanViecThiBaoNguoiGiaoVaKhongTuChoiDuocNua() throws Exception {
        Long id = give("zqan");
        assertThat(state(id)).isEqualTo("PENDING");
        assertThat(respond("zqan", id, true, "")).contains("success");
        assertThat(state(id)).isEqualTo("ACCEPTED");
        assertThat(bellTitle("zqsep")).contains("zqan đã nhận việc");
        assertThat(respond("zqan", id, false, "Bận")).contains("error");
        assertThat(state(id)).isEqualTo("ACCEPTED");
    }

    @Test
    void tuChoiPhaiCoLyDoVaLuuLichSu() throws Exception {
        Long id = give("zqan");
        assertThat(respond("zqan", id, false, "   ")).contains("Hãy ghi lý do");
        assertThat(respond("zqan", id, false, "x".repeat(501))).contains("error");
        assertThat(state(id)).isEqualTo("PENDING");

        assertThat(respond("zqan", id, false, "Đang kín việc")).contains("success");
        assertThat(repo.findById(id).orElseThrow().getDeclineReason()).isEqualTo("Đang kín việc");
        assertThat(bellTitle("zqsep")).contains("từ chối nhận việc");
        assertThat(comments.findAll()).filteredOn(c -> id.equals(c.getWorkReportId()))
                .extracting(WorkComment::getContent).containsExactly("Từ chối nhận việc: Đang kín việc");
        // Đổi ý vẫn nhận lại được
        assertThat(respond("zqan", id, true, "")).contains("success");
        assertThat(repo.findById(id).orElseThrow().getDeclineReason()).isNull();
    }

    @Test
    void chiNguoiDuocGiaoMoiTraLoiDuoc() throws Exception {
        Long id = give("zqan");
        assertThat(respond("zqsep", id, true, "")).contains("error");
        assertThat(respond("zqla", id, false, "phá")).contains("error");
        assertThat(state(id)).isEqualTo("PENDING");
    }

    @Test
    void giaoLaiThiNguoiMoiPhaiNhanConSuaMucKhacThiKhong() throws Exception {
        Long id = give("zqan");
        respond("zqan", id, false, "Bận");
        mockMvc.perform(as("zqsep", post("/work-reports/update-inline").param("id", id.toString()).param("assignee", "zqbinh")));
        WorkReport r = repo.findById(id).orElseThrow();
        assertThat(r.getAcceptStatus()).isEqualTo("PENDING");
        assertThat(r.getDeclineReason()).isNull();

        respond("zqbinh", id, true, "");
        mockMvc.perform(as("zqsep", post("/work-reports/update").param("id", id.toString())
                .param("assignee", "zqbinh").param("taskTitle", "ZqDoiTen")));
        assertThat(state(id)).isEqualTo("ACCEPTED");
        mockMvc.perform(as("zqsep", post("/work-reports/update").param("id", id.toString()).param("assignee", "")));
        assertThat(state(id)).isEqualTo("ACCEPTED");
        mockMvc.perform(as("zqsep", post("/work-reports/update").param("id", id.toString()).param("assignee", "zqsep")));
        assertThat(state(id)).isNull();
    }

    @Test
    void viecTuGiaoKhongCanNhanConViecConGiaoNguoiKhacThiCan() throws Exception {
        Long mine = give("zqsep");
        assertThat(state(mine)).isNull();
        mockMvc.perform(as("zqsep", post("/work-reports/api/create-subtask").param("parentId", mine.toString())
                .param("taskTitle", "ZqCon").param("assignee", "zqan"))).andExpect(jsonPath("$.status").value("success"));
        assertThat(repo.findByParentIdOrderByCreatedAtAsc(mine).get(0).getAcceptStatus()).isEqualTo("PENDING");
    }

    @Test
    void nhanHienTrenTrangVaViecTuChoiKhongConDemLaDangGiao() throws Exception {
        Long id = give("zqan");
        for (String view : List.of("board", "list")) {
            assertThat(page("zqan", view)).contains("Chờ bạn nhận");
            assertThat(page("zqsep", view)).contains("Chờ zqan nhận");
        }
        respond("zqan", id, false, "Bận <b>x</b>");
        assertThat(page("zqsep", "board")).contains("zqan từ chối").contains("Bận &lt;b&gt;x&lt;/b&gt;");
        var model = mockMvc.perform(as("zqan", get("/work-reports"))).andReturn().getModelAndView().getModel();
        assertThat((List<?>) model.get("myAssignedTasks")).isEmpty();
        assertThat(model.get("headerCounters")).extracting("assignedToMe").isEqualTo(0L);
    }

    private String page(String who, String view) throws Exception {
        return mockMvc.perform(as(who, get("/work-reports").param("view", view))).andReturn().getResponse().getContentAsString();
    }
}

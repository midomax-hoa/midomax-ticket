package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WorkReportRepository workReportRepository;

    @Autowired
    private WorkReportService workReportService;

    @Autowired
    private WorkCommentRepository workCommentRepository;

    private DefaultOidcUser principal(String role) {
        OidcIdToken idToken = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub", "name", "Nguoi Tao", "email", "nguoitao@midomax.vn"));
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority(role)), idToken, "name");
    }

    @Test
    void testCreateWorkReportSuccess() throws Exception {
        mockMvc.perform(post("/work-reports/create")
                        .with(oidcLogin().oidcUser(principal("ROLE_ADMIN")))
                        .param("projectName", "Dự án Helpdesk")
                        .param("taskTitle", "Thử nghiệm tạo báo cáo công việc")
                        .param("assignee", "nguoitao")
                        .param("watchers", "admin, user2")
                        .param("status", "PLANNING")
                        .param("progressPercentage", "10")
                        .param("dailyReport", "Đã khởi tạo nhiệm vụ thành công"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/work-reports"));

        List<WorkReport> reports = workReportRepository.findAll();
        assertThat(reports).isNotEmpty();
        WorkReport created = reports.stream()
                .filter(r -> "Thử nghiệm tạo báo cáo công việc".equals(r.getTaskTitle()))
                .findFirst()
                .orElse(null);

        assertThat(created).isNotNull();
        assertThat(created.getProjectName()).isEqualTo("Dự án Helpdesk");
        assertThat(created.getAssignee()).isEqualTo("nguoitao");
        assertThat(created.getWatchers()).contains("admin");
    }

    @Test
    void testDeleteWorkReportSuccess() throws Exception {
        WorkReport report = new WorkReport();
        report.setTaskTitle("Nhiệm vụ sắp xóa");
        report.setProjectName("Dự án Xóa");
        report.setAssignee("nguoitao");
        report.setCreatedBy("nguoitao");
        WorkReport saved = workReportRepository.save(report);

        mockMvc.perform(post("/work-reports/delete/" + saved.getId())
                        .with(oidcLogin().oidcUser(principal("ROLE_ADMIN"))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/work-reports"));

        assertThat(workReportRepository.findById(saved.getId())).isEmpty();
    }

    /**
     * Được giao một việc con thì phải thấy cả nhánh của việc cha đó, gồm các việc con
     * khác cùng cha do người khác phụ trách — không chỉ mỗi việc của mình.
     */
    @Test
    void testNguoiDuocGiaoViecConThayCaCacViecConCungCha() {
        WorkReport parent = new WorkReport();
        parent.setTaskTitle("Nhánh cha dùng thử");
        parent.setProjectName("Dự án chung");
        parent.setAssignee("user2");
        parent.setCreatedBy("user2");
        parent = workReportRepository.save(parent);

        WorkReport childOfOther = new WorkReport();
        childOfOther.setTaskTitle("Việc con của user2");
        childOfOther.setProjectName("Dự án chung");
        childOfOther.setAssignee("user2");
        childOfOther.setCreatedBy("user2");
        childOfOther.setParentId(parent.getId());
        childOfOther = workReportRepository.save(childOfOther);

        WorkReport childOfMine = new WorkReport();
        childOfMine.setTaskTitle("Việc con giao cho user");
        childOfMine.setProjectName("Dự án chung");
        childOfMine.setAssignee("user");
        childOfMine.setCreatedBy("user2");
        childOfMine.setParentId(parent.getId());
        childOfMine = workReportRepository.save(childOfMine);

        List<Long> visibleIds = workReportService.getVisibleReports("user").stream()
                .map(WorkReport::getId)
                .toList();

        assertThat(visibleIds).contains(childOfMine.getId(), parent.getId(), childOfOther.getId());
    }

    private WorkReport savedReport(String title, String status, java.time.LocalDateTime due) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName("Dự án Kanban");
        r.setAssignee("nguoitao");
        r.setCreatedBy("nguoitao");
        r.setStatus(status);
        r.setDueDate(due);
        return workReportRepository.save(r);
    }

    /** Chế độ Bảng render được, có đủ 3 cột và thẻ của báo cáo vừa tạo (kể cả khi lọc mặc định 7 ngày). */
    @Test
    void testBoardViewRendersColumnsAndCards() throws Exception {
        WorkReport saved = savedReport("Thẻ Kanban dùng thử <b>", "PROGRESS", null);

        String html = mockMvc.perform(get("/work-reports").param("view", "board")
                        .with(oidcLogin().oidcUser(principal("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("id=\"wrBoard\"", "data-status=\"PLANNING\"", "data-status=\"PROGRESS\"", "data-status=\"COMPLETED\"");
        assertThat(html).contains("data-id=\"" + saved.getId() + "\"");
        assertThat(html).contains("Thẻ Kanban dùng thử &lt;b&gt;").doesNotContain("Thẻ Kanban dùng thử <b>");
        assertThat(html).contains("/js/work-report-board-drag-drop.js");
    }

    /** Chế độ Lịch nhúng sự kiện JSON cho FullCalendar, có báo cáo có hạn chót. */
    @Test
    void testCalendarViewEmbedsEvents() throws Exception {
        WorkReport saved = savedReport("Việc có hạn trên lịch", "PLANNING", java.time.LocalDateTime.of(2026, 12, 20, 17, 0));

        String html = mockMvc.perform(get("/work-reports").param("view", "calendar")
                        .with(oidcLogin().oidcUser(principal("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("id=\"wrCalendar\"", "window.wrCalendarEvents", "\"id\":\"" + saved.getId() + "\"", "2026-12-20T17:00:00");
        assertThat(html).doesNotContain("Tháng 07/2026");
    }

    /** Timeline vẽ thanh cho việc có hạn trong khung 24 ngày; Dashboard có 4 ô số liệu + biểu đồ; đầu trang có 5 tab. */
    @Test
    void testTimelineAndDashboardViewsRender() throws Exception {
        WorkReport saved = savedReport("Việc trên timeline <i>", "PROGRESS", java.time.LocalDateTime.now().plusDays(3));

        String timeline = mockMvc.perform(get("/work-reports").param("view", "timeline")
                        .with(oidcLogin().oidcUser(principal("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(timeline).contains("class=\"wr-tl\"", "data-tl-id=\"" + saved.getId() + "\"", "wr-tl-bar", "wr-tl-now");
        assertThat(timeline).contains("Việc trên timeline &lt;i&gt;").doesNotContain("Việc trên timeline <i>");
        assertThat(timeline).contains("view=timeline", "view=dashboard", "view=board", "id=\"wrSearch\"", "id=\"taskDetailModal\"");

        String dash = mockMvc.perform(get("/work-reports").param("view", "dashboard")
                        .with(oidcLogin().oidcUser(principal("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(dash).contains("Tổng công việc", "Chờ người tạo chốt", "Việc theo người phụ trách", "Chấm SLA", "conic-gradient(");
    }

    /** Kéo thẻ sang cột khác = POST update-inline với status mới (endpoint mà Bảng dùng). */
    @Test
    void testDragCardToAnotherColumnUpdatesStatus() throws Exception {
        WorkReport saved = savedReport("Thẻ sẽ được kéo", "PLANNING", null);

        String body = mockMvc.perform(post("/work-reports/update-inline")
                        .with(oidcLogin().oidcUser(principal("ROLE_ADMIN")))
                        .param("id", String.valueOf(saved.getId()))
                        .param("status", "PROGRESS"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(body).isEqualTo("success");
        assertThat(workReportRepository.findById(saved.getId()).orElseThrow().getStatus()).isEqualTo("PROGRESS");
    }

    /** Thả Thích / Tim cho bình luận: bấm lần 1 là thả, lần 2 là gỡ; loại lạ bị từ chối; chi tiết trả kèm cảm xúc. */
    @Test
    void testReactToCommentTogglesLikeAndHeart() throws Exception {
        WorkReport saved = savedReport("Việc có bình luận", "PROGRESS", null);
        WorkComment comment = workCommentRepository.save(new WorkComment(saved.getId(), "admin", "Xong phần mạng chưa?"));
        String cid = String.valueOf(comment.getId());

        String liked = react(cid, "LIKE").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(liked).contains("\"LIKE\":{").contains("\"count\":1").contains("\"mine\":[\"LIKE\"]").contains("nguoitao");
        react(cid, "HEART").andExpect(status().isOk());

        String detail = mockMvc.perform(get("/work-reports/detail/" + saved.getId())
                        .with(oidcLogin().oidcUser(principal("ROLE_ADMIN"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(detail).contains("\"reactions\":{\"" + cid + "\":").contains("\"HEART\"");

        String unliked = react(cid, "LIKE").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(unliked).contains("\"mine\":[\"HEART\"]");
        react(cid, "ANGRY").andExpect(status().isBadRequest());
        react("999999999", "LIKE").andExpect(status().isNotFound());
    }

    private org.springframework.test.web.servlet.ResultActions react(String commentId, String type) throws Exception {
        return mockMvc.perform(post("/work-reports/comments/react")
                .with(oidcLogin().oidcUser(principal("ROLE_ADMIN")))
                .param("commentId", commentId)
                .param("type", type));
    }
}

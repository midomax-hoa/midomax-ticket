package vn.midomax.helpdesk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Bảng của một công việc: ?view=board&task=id chỉ còn việc cha + việc con, nằm đúng cột trạng thái. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportTaskBoardTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository repo;

    private WorkReport parent;

    @BeforeEach
    void data() {
        parent = task("ZqCha", null, "zqan", "PROGRESS");
        task("ZqConChua", parent.getId(), "zqan", "PLANNING");
        task("ZqConDang", parent.getId(), "zqbinh", "PROGRESS");
        task("ZqConXong", parent.getId(), "zqan", "COMPLETED");
        WorkReport other = task("ZqChaKhac", null, "zqan", "PROGRESS");
        task("ZqConKhac", other.getId(), "zqan", "PROGRESS");
    }

    private WorkReport task(String title, Long parentId, String assignee, String status) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setParentId(parentId);
        r.setProjectName("ZqDuAn");
        r.setAssignee(assignee);
        r.setCreatedBy("zqsep");
        r.setStatus(status);
        return repo.save(r);
    }

    private MvcResult board(String me, String task, String... more) throws Exception {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", me, "name", me, "email", me + "@midomax.vn"));
        var req = get("/work-reports").param("view", "board");
        if (task != null) req.param("task", task);
        for (int i = 0; i < more.length; i += 2) req.param(more[i], more[i + 1]);
        return mockMvc.perform(req.with(oidcLogin().oidcUser(
                        new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_IT")), token, "name"))))
                .andExpect(status().isOk()).andReturn();
    }

    /** "TRẠNG THÁI:tên việc" của mọi thẻ, theo thứ tự hiển thị. */
    @SuppressWarnings("unchecked")
    private static List<String> cards(MvcResult res) {
        var cols = (List<WorkReportBoardAndCalendarViewBuilder.BoardColumn>) res.getModelAndView().getModel().get("boardColumns");
        return cols.stream().flatMap(c -> c.getCards().stream().map(r -> c.getStatus() + ":" + r.getTaskTitle()))
                .collect(Collectors.toList());
    }

    @Test
    void chonMotViecThiMoiViecConLaMotThe() throws Exception {
        MvcResult res = board("zqsep", parent.getId().toString());
        assertThat(cards(res)).containsExactlyInAnyOrder("PROGRESS:ZqCha", "PLANNING:ZqConChua", "PROGRESS:ZqConDang", "COMPLETED:ZqConXong");
        assertThat(cards(res).indexOf("PROGRESS:ZqCha")).isLessThan(cards(res).indexOf("PROGRESS:ZqConDang")); // việc cha ghim đầu cột
        assertThat(res.getResponse().getContentAsString()).contains("data-task=\"" + parent.getId() + "\"")
                .contains("Thêm việc con").contains("assignee=zqan&amp;project=ALL&amp;status=ALL&amp;dateFilter=ALL&amp;task=" + parent.getId());
    }

    @Test
    void tickHaiViecThiChiHienCacViecCha() throws Exception {
        WorkReport third = task("ZqChaBa", null, "zqan", "PLANNING");
        MvcResult res = board("zqsep", parent.getId().toString(), "task", third.getId().toString());
        assertThat(cards(res)).containsExactlyInAnyOrder("PROGRESS:ZqCha", "PLANNING:ZqChaBa");
        assertThat(res.getResponse().getContentAsString()).contains("2 công việc").doesNotContain("data-add-card") // thẻ mới sẽ không lọt bộ lọc
                .doesNotContain("id=\"wrProjectBtn\"").contains("task=" + parent.getId() + "&amp;task=" + third.getId());
    }

    @Test
    void locNguoiTrongBangCuaViecVanGiuViecCha() throws Exception {
        assertThat(cards(board("zqsep", parent.getId().toString(), "assignee", "zqbinh")))
                .containsExactlyInAnyOrder("PROGRESS:ZqCha", "PROGRESS:ZqConDang");
    }

    @Test
    void bangTongKhongDoiVaCoLinkMoBangCuaTungViec() throws Exception {
        MvcResult res = board("zqsep", null);
        assertThat(cards(res)).containsExactlyInAnyOrder("PROGRESS:ZqCha", "PROGRESS:ZqChaKhac");
        String html = res.getResponse().getContentAsString();
        assertThat(html).contains("task=" + parent.getId()).doesNotContain("data-task=").doesNotContain("&amp;task=\"");
    }

    @Test
    void chiThayViecConDuocPhepXemVaKhongDuocThemVaoViecCha() throws Exception {
        MvcResult res = board("zqbinh", parent.getId().toString()); // chỉ được giao 1 việc con
        assertThat(cards(res)).containsExactlyInAnyOrder("PROGRESS:ZqCha", "PROGRESS:ZqConDang");
        assertThat(res.getResponse().getContentAsString()).doesNotContain("data-add-card");
    }

    @Test
    void viecKhongDuocXemThiVeBangTongKemThongBao() throws Exception {
        for (String id : List.of(parent.getId().toString(), "abc", "999999999999999999")) {
            MvcResult res = board("zqnguoila", id);
            assertThat(cards(res)).isEmpty();
            assertThat(res.getResponse().getContentAsString()).contains("không còn trên Bảng").doesNotContain("ZqCha");
        }
    }
}

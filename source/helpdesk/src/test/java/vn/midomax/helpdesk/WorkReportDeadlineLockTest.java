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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/** Hạn chót đã đặt: chỉ người tạo việc / Admin được đổi, người được giao và người theo dõi thì không. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportDeadlineLockTest {

    private static final LocalDateTime DUE = LocalDateTime.of(2030, 1, 23, 17, 0);

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository repo;

    private MockHttpServletRequestBuilder as(String handle, String role, MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "name", handle, "email", handle + "@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority(role)), token, "name")));
    }

    private WorkReport task(Long parentId, LocalDateTime due) {
        WorkReport r = new WorkReport();
        r.setTaskTitle("ZqHan");
        r.setProjectName("ZqDuAn");
        r.setAssignee("zqan");
        r.setCreatedBy("zqsep");
        r.setWatchers("zqtheodoi,zqadmin");
        r.setStatus("PROGRESS");
        r.setParentId(parentId);
        r.setDueDate(due);
        return repo.save(r);
    }

    private String inline(String who, String role, Long id, String due) throws Exception {
        return mockMvc.perform(as(who, role, post("/work-reports/update-inline").param("id", id.toString()).param("dueDate", due)))
                .andReturn().getResponse().getContentAsString();
    }

    private LocalDateTime dueOf(Long id) {
        return repo.findById(id).orElseThrow().getDueDate();
    }

    @Test
    void nguoiDuocGiaoVaTheoDoiKhongDoiHayXoaDuocHan() throws Exception {
        Long id = task(null, DUE).getId();
        for (String who : List.of("zqan", "zqtheodoi")) {
            assertThat(inline(who, "ROLE_IT", id, "2030-02-28 17:00")).startsWith("error: Hạn chót đã được đặt");
            assertThat(inline(who, "ROLE_IT", id, "")).startsWith("error: ");
        }
        assertThat(dueOf(id)).isEqualTo(DUE);
    }

    @Test
    void nguoiTaoVaAdminDoiDuoc() throws Exception {
        Long id = task(null, DUE).getId();
        assertThat(inline("zqsep", "ROLE_IT", id, "2030-02-01 08:00")).isEqualTo("success");
        assertThat(dueOf(id)).isEqualTo(LocalDateTime.of(2030, 2, 1, 8, 0));
        assertThat(inline("zqadmin", "ROLE_ADMIN", id, "2030-02-02 08:00")).isEqualTo("success");
    }

    @Test
    void formCapNhatVanLuuTienDoNhungGiuHanCu() throws Exception {
        Long id = task(null, DUE).getId();
        mockMvc.perform(as("zqan", "ROLE_IT", post("/work-reports/update").param("id", id.toString())
                .param("progressPercentage", "40").param("dueDateStr", "2030-02-28 17:00")));
        assertThat(repo.findById(id).orElseThrow().getProgressPercentage()).isEqualTo(40);
        assertThat(dueOf(id)).isEqualTo(DUE);
    }

    @Test
    void viecChuaCoHanThiNguoiNhanDatDuocConViecConTheoHanChaThiKhoa() throws Exception {
        Long open = task(null, null).getId();
        assertThat(inline("zqan", "ROLE_IT", open, "2030-03-01 17:00")).isEqualTo("success");
        Long child = task(task(null, DUE).getId(), null).getId();
        assertThat(inline("zqan", "ROLE_IT", child, "2030-03-01 17:00")).startsWith("error: ");
    }

    @Test
    void khongDatHanViecChaDeDeLenHanDaKhoaCuaViecCon() throws Exception {
        Long parent = task(null, null).getId();
        Long middle = task(parent, null).getId();
        task(middle, DUE);
        assertThat(inline("zqan", "ROLE_IT", parent, "2035-01-01 08:00")).startsWith("error: Việc con");
        mockMvc.perform(as("zqan", "ROLE_IT", post("/work-reports/update").param("id", parent.toString())
                .param("dueDateStr", "2035-01-01 08:00")));
        assertThat(dueOf(parent)).isNull();
        assertThat(inline("zqsep", "ROLE_IT", parent, "2035-01-01 08:00")).isEqualTo("success");
    }

    @Test
    void hanCuaChauAnTheoViecConDaCoHanThiKhongChanViecCha() throws Exception {
        Long parent = task(null, null).getId();
        WorkReport mine = task(parent, DUE);
        mine.setCreatedBy("zqan");
        repo.save(mine);
        task(mine.getId(), null); // do zqsep tạo, ăn theo hạn của việc con zqan
        assertThat(inline("zqan", "ROLE_IT", parent, "2035-01-01 08:00")).isEqualTo("success");
    }

    @Test
    void chiTietVaDanhSachBaoKhoaDungNguoi() throws Exception {
        Long id = task(null, DUE).getId();
        mockMvc.perform(as("zqan", "ROLE_IT", get("/work-reports/detail/" + id))).andExpect(jsonPath("$.dueLocked").value(true));
        mockMvc.perform(as("zqsep", "ROLE_IT", get("/work-reports/detail/" + id))).andExpect(jsonPath("$.dueLocked").value(false));
        for (String who : List.of("zqan", "zqsep")) {
            String html = mockMvc.perform(as(who, "ROLE_IT", get("/work-reports").param("view", "list")))
                    .andReturn().getResponse().getContentAsString();
            assertThat(html).contains("data-due-locked=\"" + who.equals("zqan") + "\"");
            assertThat(html).contains("data-locked=\"" + who.equals("zqan") + "\"");
        }
    }
}

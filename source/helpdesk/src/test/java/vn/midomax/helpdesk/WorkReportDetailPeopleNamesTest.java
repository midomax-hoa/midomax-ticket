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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Modal chi tiết công việc hiện HỌ TÊN thay vì tài khoản đăng nhập (dev02) cho phụ trách / theo dõi / người tạo. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportDetailPeopleNamesTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository workReportRepository;
    @Autowired private AppUserRepository appUserRepository;

    @Test
    void chiTietTraKemHoTenCuaNguoiTrongViec() throws Exception {
        appUserRepository.save(new AppUser("zqphutrach@midomax.vn", "Nguyễn Văn Phụ Trách", "USER"));
        appUserRepository.save(new AppUser("zqtheodoi@midomax.vn", "Trần Thị Theo Dõi", "USER"));
        appUserRepository.save(new AppUser("zqnguoingoai@midomax.vn", "Người Không Liên Quan", "USER"));

        WorkReport r = new WorkReport();
        r.setTaskTitle("Việc thử họ tên");
        r.setProjectName("Dự án thử");
        r.setCreatedBy("zqnguoitao");
        r.setAssignee("zqphutrach");
        r.setWatchers("zqtheodoi, zqchuaco"); // dữ liệu thật lưu dạng tài khoản "tin,trung"
        WorkReport saved = workReportRepository.save(r);

        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub", "name", "Zq Nguoi Tao", "email", "zqnguoitao@midomax.vn"));
        DefaultOidcUser me = new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), token, "name");

        mockMvc.perform(get("/work-reports/detail/" + saved.getId()).with(oidcLogin().oidcUser(me)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.names.zqphutrach").value("Nguyễn Văn Phụ Trách"))
                .andExpect(jsonPath("$.names.zqtheodoi").value("Trần Thị Theo Dõi"))
                // không lộ danh bạ: người không có trong việc thì không trả về
                .andExpect(jsonPath("$.names.zqnguoingoai").doesNotExist())
                // chưa có họ tên trong hệ thống → không có khoá, JS giữ tên tài khoản
                .andExpect(jsonPath("$.names.zqchuaco").doesNotExist());
    }

    @Test
    void handleBoPhanSauACongVaViThuong() {
        assertThat(WorkReportPeopleNames.handleOf(" Dev02@Midomax.vn ")).isEqualTo("dev02");
        assertThat(WorkReportPeopleNames.handleOf(null)).isEmpty();
    }

    @Test
    void doiTaiKhoanSangHoTenVaChuCaiAvatar() {
        WorkReportPeopleNames people = WorkReportPeopleNames.of(List.of(
                new AppUser("anbpt@midomax.vn", "Bùi Phạm Thúy An", "USER"),
                new AppUser("tin@midomax.vn", "Nguyễn Trọng Tín (IT)", "USER"),
                new AppUser("trung1@midomax.vn", "Lê Văn Trung", "USER"),
                new AppUser("trung2@midomax.vn", "lê văn trung", "USER"),
                new AppUser("chuaten@midomax.vn", " ", "USER")));

        assertThat(people.name("anbpt")).isEqualTo("Bùi Phạm Thúy An");
        assertThat(people.name(" ANBPT@midomax.vn")).isEqualTo("Bùi Phạm Thúy An");
        assertThat(people.initial("anbpt")).as("tên gọi, không phải họ").isEqualTo("A");
        assertThat(people.initial("tin")).as("bỏ phần trong ngoặc").isEqualTo("T");
        assertThat(people.name("trung1")).as("trùng họ tên thì kèm tài khoản").isEqualTo("Lê Văn Trung (trung1)");
        assertThat(people.initial("trung2")).isEqualTo("T");
        assertThat(people.name("chuaten@midomax.vn")).as("chưa có họ tên").isEqualTo("chuaten");
        assertThat(people.name(null)).isEmpty();
        assertThat(people.initial("")).isEqualTo("?");
        assertThat(java.util.stream.Stream.of("trung2", "tin", "trung1", "anbpt").sorted(people.byName()).toList())
                .as("xếp theo họ tên").containsExactly("anbpt", "trung1", "trung2", "tin");
    }

    @Test
    void moiCheDoXemHienHoTenThayTaiKhoan() throws Exception {
        appUserRepository.save(new AppUser("zqnguoitao@midomax.vn", "Đỗ Thị Người Tạo", "USER"));
        appUserRepository.save(new AppUser("zqphutrach@midomax.vn", "Nguyễn Văn Phụ Trách", "USER"));
        WorkReport r = new WorkReport();
        r.setTaskTitle("Việc thử họ tên");
        r.setProjectName("Dự án thử");
        r.setCreatedBy("zqnguoitao");
        r.setAssignee("zqphutrach");
        r.setStatus("PROGRESS");
        workReportRepository.save(r);
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub", "name", "Zq Nguoi Tao", "email", "zqnguoitao@midomax.vn"));
        DefaultOidcUser me = new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), token, "name");

        for (String view : List.of("board", "list", "timeline", "dashboard", "backlog", "calendar")) {
            String html = mockMvc.perform(get("/work-reports").param("view", view).with(oidcLogin().oidcUser(me)))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            // Chữ hiện ra (nội dung thẻ) không còn tài khoản; link lọc và giá trị gửi đi vẫn là tài khoản
            assertThat(html).as(view).contains(">Nguyễn Văn Phụ Trách<", "assignee=zqphutrach")
                    .doesNotContain(">zqphutrach<", ">ZQPHUTRACH<", ">zqnguoitao<", ">ZQNGUOITAO<");
        }
    }
}

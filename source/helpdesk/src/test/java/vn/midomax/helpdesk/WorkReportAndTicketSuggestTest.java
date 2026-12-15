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
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Gợi ý tìm kiếm server-side (tối đa 10) cho Báo cáo công việc, tag @người và Quản lý Ticket. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportAndTicketSuggestTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkReportRepository workReportRepository;
    @Autowired private TicketRepository ticketRepository;

    /** Principal giống production: name = tên hiển thị (ở đây đặt trùng handle để khớp luật phạm vi), email là claim riêng. */
    private MockHttpServletRequestBuilder as(String role, String handle, MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "name", handle, "email", handle + "@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority(role)), token, "name")));
    }

    private JsonNode call(MockHttpServletRequestBuilder req) throws Exception {
        String body = mockMvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JSON.readTree(body);
    }

    private WorkReport report(String title, String assignee, String createdBy, Long parentId) {
        WorkReport r = new WorkReport();
        r.setTaskTitle(title);
        r.setProjectName("Helpdesk");
        r.setAssignee(assignee);
        r.setCreatedBy(createdBy);
        r.setStatus("PLANNING");
        r.setProgressPercentage(0);
        r.setParentId(parentId);
        return workReportRepository.save(r);
    }

    @Test
    void workReportSuggestFindsByTitleAndByIdIncludingChildren() throws Exception {
        WorkReport parent = report("ZqSuggestA cha", "tester1", "tester1", null);
        WorkReport child = report("ZqSuggestA con", "tester1", "tester1", parent.getId());

        JsonNode byTitle = call(as("ROLE_IT", "tester1", get("/work-reports/api/suggest").param("q", "zqsuggesta")));
        assertThat(byTitle.get("items")).hasSize(2);
        assertThat(byTitle.get("more").asBoolean()).isFalse();
        // Mới nhất trước: việc con (id lớn hơn) đứng trước và có dấu "việc con"
        assertThat(byTitle.get("items").get(0).get("id").asLong()).isEqualTo(child.getId());
        assertThat(byTitle.get("items").get(0).get("subtitle").asText()).contains("#" + child.getId(), "việc con");
        assertThat(byTitle.get("items").get(0).get("badge").asText()).isEqualTo("Lên kế hoạch");

        // "#id" khớp đúng mã lên đầu
        JsonNode byId = call(as("ROLE_IT", "tester1", get("/work-reports/api/suggest").param("q", "#" + parent.getId())));
        assertThat(byId.get("items").get(0).get("id").asLong()).isEqualTo(parent.getId());
    }

    @Test
    void workReportSuggestCapsAtTenAndFlagsMore() throws Exception {
        for (int i = 0; i < 12; i++) report("ZqSuggestB việc " + i, "tester1", "tester1", null);
        JsonNode res = call(as("ROLE_IT", "tester1", get("/work-reports/api/suggest").param("q", "ZqSuggestB")));
        assertThat(res.get("items")).hasSize(10);
        assertThat(res.get("more").asBoolean()).isTrue();
    }

    @Test
    void workReportSuggestEmptyQueryReturnsNothing() throws Exception {
        JsonNode res = call(as("ROLE_ADMIN", "adminx", get("/work-reports/api/suggest").param("q", "   ")));
        assertThat(res.get("items")).isEmpty();
        assertThat(res.get("more").asBoolean()).isFalse();
    }

    @Test
    void workReportSuggestOnlyReturnsItemsInUsersScope() throws Exception {
        report("ZqSuggestC của tôi", "usera", "usera", null);
        report("ZqSuggestC của người khác", "userb", "userb", null);
        WorkReport watched = report("ZqSuggestC tôi theo dõi", "userb", "userb", null);
        watched.setWatchers("usera");
        workReportRepository.save(watched);

        // Mọi vai trò chỉ thấy việc mình làm / tạo / được tag
        JsonNode res = call(as("ROLE_IT", "usera", get("/work-reports/api/suggest").param("q", "ZqSuggestC")));
        List<String> titles = new java.util.ArrayList<>();
        res.get("items").forEach(n -> titles.add(n.get("title").asText()));
        assertThat(titles).containsExactlyInAnyOrder("ZqSuggestC của tôi", "ZqSuggestC tôi theo dõi");

        // Kể cả Admin: không liên quan thì không thấy
        JsonNode admin = call(as("ROLE_ADMIN", "adminx", get("/work-reports/api/suggest").param("q", "ZqSuggestC")));
        assertThat(admin.get("items")).isEmpty();
    }

    /** Tìm theo tiêu đề rồi trả về danh sách tiêu đề người đó nhìn thấy. */
    private List<String> titlesSeenBy(String role, String handle, String q) throws Exception {
        List<String> titles = new java.util.ArrayList<>();
        call(as(role, handle, get("/work-reports/api/suggest").param("q", q)))
                .get("items").forEach(n -> titles.add(n.get("title").asText()));
        return titles;
    }

    @Test
    void newlyCreatedReportIsSeenOnlyByCreatorAndTaggedPeople() throws Exception {
        // creatora tạo báo cáo, không chọn người làm, tag taggedb
        mockMvc.perform(as("ROLE_IT", "creatora", org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/work-reports/create")
                        .param("taskTitle", "ZqVisibleNew báo cáo mới")
                        .param("watchers", "taggedb")))
                .andExpect(status().is3xxRedirection());

        assertThat(titlesSeenBy("ROLE_IT", "creatora", "ZqVisibleNew")).containsExactly("ZqVisibleNew báo cáo mới");
        assertThat(titlesSeenBy("ROLE_IT", "taggedb", "ZqVisibleNew")).containsExactly("ZqVisibleNew báo cáo mới");
        // Người không liên quan — kể cả Admin, kể cả "tin" (mặc định người làm cũ) — không thấy
        assertThat(titlesSeenBy("ROLE_IT", "otherc", "ZqVisibleNew")).isEmpty();
        assertThat(titlesSeenBy("ROLE_IT", "tin", "ZqVisibleNew")).isEmpty();
        assertThat(titlesSeenBy("ROLE_ADMIN", "adminx", "ZqVisibleNew")).isEmpty();
    }

    @Test
    void suggestPeopleReturnsAtMostTenWithKeyAndValue() throws Exception {
        JsonNode all = call(as("ROLE_ADMIN", "adminx", get("/work-reports/api/suggest-people")));
        assertThat(all.size()).isLessThanOrEqualTo(10);
        all.forEach(n -> {
            assertThat(n.get("value").asText()).isNotBlank().doesNotContain("@");
            assertThat(n.get("key").asText()).isNotBlank();
        });
        JsonNode none = call(as("ROLE_ADMIN", "adminx", get("/work-reports/api/suggest-people").param("q", "zzqqxx-khong-co")));
        assertThat(none).isEmpty();
    }

    private Ticket ticket(String reporter, String title) {
        Ticket t = new Ticket();
        t.setTitle(title);
        t.setCategory(ItGroup.SOFTWARE.name());
        t.setPriority("LOW");
        t.setStatus("OPEN");
        t.setReporterName(reporter);
        t.setCreatedAt(LocalDateTime.now());
        t.setSlaDeadline(LocalDateTime.now().plusDays(1));
        return ticketRepository.save(t);
    }

    @Test
    void ticketSuggestForUserOnlyShowsOwnTickets() throws Exception {
        Ticket mine = ticket("usera@midomax.vn", "ZqSuggestT của tôi");
        ticket("userb@midomax.vn", "ZqSuggestT của người khác");

        JsonNode res = call(as("ROLE_USER", "usera", get("/ticket-management/api/suggest").param("q", "ZqSuggestT")));
        assertThat(res.get("items")).hasSize(1);
        assertThat(res.get("items").get(0).get("id").asLong()).isEqualTo(mine.getId());
        assertThat(res.get("items").get(0).get("badge").asText()).isEqualTo("Đang chờ");

        // Admin thấy cả hai
        JsonNode admin = call(as("ROLE_ADMIN", "adminx", get("/ticket-management/api/suggest").param("q", "ZqSuggestT")));
        assertThat(admin.get("items")).hasSize(2);
    }

    @Test
    void ticketSuggestEmptyQueryReturnsNothing() throws Exception {
        JsonNode res = call(as("ROLE_USER", "usera", get("/ticket-management/api/suggest").param("q", "")));
        assertThat(res.get("items")).isEmpty();
    }
}

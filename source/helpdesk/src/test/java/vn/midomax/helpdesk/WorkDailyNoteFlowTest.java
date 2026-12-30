package vn.midomax.helpdesk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Ghi chép daily qua trang thật: quyền, chỉ hôm nay, điền sẵn, chuông một lần, dự án đóng, chữ hiện nguyên văn. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkDailyNoteFlowTest {

    private static final LocalDate TODAY = LocalDate.now();

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkProjectService projects;
    @Autowired private WorkMeetingService meetings;
    @Autowired private WorkDailyNoteRepository notes;
    @Autowired private AppUserRepository users;
    @Autowired private NotificationRepository notifications;
    @MockitoBean private GraphEmailService graphEmailService; // không bao giờ gọi Microsoft

    private Long id;

    @BeforeEach
    void setUp() {
        String[][] people = {{"dnpo", "Dn Lê Chủ"}, {"dnsm", "Dn Trần Điều"}, {"dnmem", "Dn Phạm Làm"}, {"dnout", "Dn Vũ Ngoài"}};
        for (String[] p : people) users.save(new AppUser(p[0] + "@midomax.vn", p[1], "ROLE_USER"));
        id = projects.create("Dn Dự án", WorkProjectService.Charter.EMPTY, "dnpo", false).getId();
        projects.addMember(id, "dnsm", WorkProjectRole.SCRUM_MASTER, "dnpo", false);
        projects.addMember(id, "dnmem", WorkProjectRole.MEMBER, "dnpo", false);
    }

    // ===== Đồ nghề =====

    private ResultActions as(String handle, String role, MockHttpServletRequestBuilder req) throws Exception {
        String email = handle + "@midomax.vn";
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "email", email, "preferred_username", email));
        return mockMvc.perform(req.with(oidcLogin().oidcUser(new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority(role)), token, "preferred_username"))));
    }

    private ResultActions as(String handle, MockHttpServletRequestBuilder req) throws Exception {
        return as(handle, "ROLE_IT", req);
    }

    private String html(String handle, MockHttpServletRequestBuilder req) throws Exception {
        return as(handle, req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    /** Phần của dự án, bỏ đầu khung chung (avatar mọi người, việc của chính người xem) giống trang Bảng. */
    private static String content(String page) {
        return page.substring(page.indexOf("class=\"wp-section\""));
    }

    private MockHttpServletRequestBuilder tab() {
        return get("/work-reports/projects/" + id).param("tab", "daily");
    }

    private MockHttpServletRequestBuilder write(LocalDate day, String done, String plan, String blocker) {
        return post("/work-reports/projects/" + id + "/daily").param("date", day.toString())
                .param("done", done).param("plan", plan).param("blocker", blocker);
    }

    private ResultActions save(String handle, String done, String plan, String blocker) throws Exception {
        return as(handle, write(TODAY, done, plan, blocker)).andExpect(redirectedUrl("/work-reports/projects/" + id + "?tab=daily"));
    }

    private void old(String handle, int daysAgo, String plan, String blocker) {
        WorkDailyNote n = new WorkDailyNote(id, handle, TODAY.minusDays(daysAgo));
        n.write(null, plan, blocker);
        notes.saveAndFlush(n);
    }

    private long bells(String handle) {
        return notifications.findAll().stream()
                .filter(n -> handle.equals(n.getRecipient()) && n.getTitle().contains("đang vướng")).count();
    }

    // ===== Quyền =====

    @Test
    void outsidersNeitherReadNorWrite() throws Exception {
        save("dnmem", "DnBiMat", "", "").andExpect(flash().attributeExists("successMessage"));

        as("dnout", tab()).andExpect(redirectedUrl("/work-reports/projects"));
        String admin = as("dnadmin", "ROLE_ADMIN", tab()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(admin).contains("Bạn không ở trong dự án này").doesNotContain("DnBiMat", "name=\"blocker\"");
        assertThat(content(admin)).doesNotContain("Dn Phạm Làm");
        as("dnout", write(TODAY, "DnChui", "", "")).andExpect(status().isNotFound());
        as("dnadmin", "ROLE_ADMIN", write(TODAY, "DnChui", "", "")).andExpect(status().isNotFound());
        assertThat(notes.findByProjectIdAndNoteDate(id, TODAY)).extracting(WorkDailyNote::getDone).containsExactly("DnBiMat");
    }

    // ===== Chỉ hôm nay, lưu nhiều lần =====

    @Test
    void savingTwiceKeepsOneNoteAndLastTextWins() throws Exception {
        save("dnmem", "Lần một", "Kế một", "");
        save("dnmem", "Lần hai", "", "").andExpect(flash().attributeExists("successMessage"));

        assertThat(notes.findByProjectIdAndNoteDate(id, TODAY)).singleElement().satisfies(n -> {
            assertThat(n.getHandle()).isEqualTo("dnmem");
            assertThat(n.getDone()).isEqualTo("Lần hai");
            assertThat(n.getPlan()).isNull();
        });
        assertThat(html("dnmem", tab())).contains("Lần hai", "Lưu thay đổi").doesNotContain("Lần một");
    }

    @Test
    void onlyTodayAndValidTextAreAccepted() throws Exception {
        for (LocalDate day : new LocalDate[]{TODAY.minusDays(1), TODAY.plusDays(1)}) {
            as("dnmem", write(day, "DnNgayKhac", "", "")).andExpect(flash().attributeExists("errorMessage", "dailyForm"));
        }
        save("dnmem", "  ", "", "\r\n").andExpect(flash().attributeExists("errorMessage", "dailyForm"));
        save("dnmem", "", "a".repeat(2001), "").andExpect(flash().attributeExists("errorMessage", "dailyForm"));
        assertThat(notes.findAll()).noneMatch(n -> n.getProjectId().equals(id));

        // Xuống dòng CRLF chỉ tính một ký tự, giống ô nhập
        save("dnmem", "", "a\r\n".repeat(1000), "").andExpect(flash().attributeExists("successMessage"));
        String kept = html("dnmem", tab().flashAttr("errorMessage", "Lỗi").flashAttr("dailyForm", Map.of("done", "Đang gõ dở")));
        assertThat(kept).contains("Đang gõ dở</textarea>");
    }

    @Test
    void oldDaysAreReadOnlyAndBadDatesMeanToday() throws Exception {
        old("dnmem", 1, "DnKeHoachCu", null);

        String past = html("dnmem", tab().param("date", TODAY.minusDays(1).toString()));
        assertThat(past).contains("DnKeHoachCu", "Ngày sau", "date=" + TODAY.minusDays(2)).doesNotContain("name=\"blocker\"");
        for (String bad : new String[]{"abc", "2027-13-40", TODAY.plusDays(3).toString(), "-999999999-01-01"}) {
            assertThat(html("dnmem", tab().param("date", bad))).contains("name=\"date\" value=\"" + TODAY + "\"").doesNotContain("Ngày sau");
        }
    }

    // ===== Điền sẵn =====

    @Test
    void yesterdayBoxIsPrefilledFromLatestPlanWithoutSaving() throws Exception {
        old("dnmem", 5, "DnKeHoachXa", null);
        old("dnmem", 3, "DnKeHoachGan", null);
        old("dnsm", 1, "DnCuaNguoiKhac", null);

        String page = html("dnmem", tab());
        assertThat(page).contains("DnKeHoachGan</textarea>", "điền sẵn", TODAY.minusDays(3).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")))
                .doesNotContain("DnKeHoachXa", "DnCuaNguoiKhac");
        assertThat(notes.findByProjectIdAndNoteDate(id, TODAY)).isEmpty();
    }

    // ===== Danh sách cả nhóm =====

    @Test
    void blockedPeopleComeFirstAndMissingAreNamed() throws Exception {
        save("dnpo", "DnViecChu", "", "");
        save("dnmem", "DnViecLam", "", "DnKetQuyen");

        String page = html("dnpo", tab());
        String list = page.substring(page.indexOf("Cả nhóm trong ngày"));
        assertThat(list).containsSubsequence("Dn Phạm Làm", "DnKetQuyen", "Dn Lê Chủ", "DnViecChu", "Chưa ghi (1)", "Dn Trần Điều");
        assertThat(page.substring(page.indexOf("id=\"main-content\"")).replaceAll("value=\"[^\"]*\"", ""))
                .doesNotContain("dnpo", "dnsm", "dnmem");
    }

    @Test
    void peopleWhoLeftStayInHistoryButAreNotMissing() throws Exception {
        old("dnmem", 1, "DnTruocKhiRoi", null);
        projects.removeMember(id, "dnmem", "dnpo", false);

        // Ngày cũ không nêu ai "chưa ghi"; hôm nay chỉ nêu người còn trong dự án
        assertThat(html("dnpo", tab().param("date", TODAY.minusDays(1).toString()))).contains("Dn Phạm Làm", "DnTruocKhiRoi")
                .doesNotContain("Chưa ghi (");
        assertThat(content(html("dnpo", tab()))).contains("Chưa ghi (2)").doesNotContain("Dn Phạm Làm");
    }

    @Test
    void nothingAnswersAreNotBlockers() throws Exception {
        for (String none : new String[]{"Không", "  KHONG. ", "không có!", "Không có gì...", "ko", "K", "no", "None", "Chưa", "-", "."}) {
            save("dnmem", "x", "", none).andExpect(flash().attributeExists("successMessage"));
            assertThat(notes.findByProjectIdAndNoteDate(id, TODAY)).as(none).singleElement()
                    .extracting(WorkDailyNote::getBlocker).isNull();
        }
        assertThat(bells("dnpo") + bells("dnsm")).isZero();

        save("dnmem", "x", "", "không có xe");
        assertThat(notes.findByProjectIdAndNoteDate(id, TODAY)).singleElement()
                .extracting(WorkDailyNote::getBlocker).isEqualTo("không có xe");
        assertThat(bells("dnpo")).isEqualTo(1);
    }

    // ===== Chuông =====

    @Test
    void managersAreBelledOnceWhenSomeoneGetsBlocked() throws Exception {
        save("dnmem", "x", "", "");
        assertThat(bells("dnpo") + bells("dnsm")).isZero();

        save("dnmem", "x", "", "DnKet");
        save("dnmem", "x", "", "DnKet đã sửa chữ");
        assertThat(bells("dnpo")).isEqualTo(1);
        assertThat(bells("dnsm")).isEqualTo(1);
        assertThat(bells("dnmem")).isZero();
        assertThat(notifications.findAll()).anySatisfy(n -> {
            assertThat(n.getRecipient()).isEqualTo("dnpo");
            assertThat(n.getTitle()).contains("Dn Phạm Làm", "Dn Dự án");
            assertThat(n.getLinkUrl()).isEqualTo("/work-reports/projects/" + id + "?tab=daily&date=" + TODAY);
        });

        // Scrum Master tự ghi vướng: chỉ PO nhận
        save("dnsm", "", "", "DnSmKet");
        assertThat(bells("dnpo")).isEqualTo(2);
        assertThat(bells("dnsm")).isEqualTo(1);
        verifyNoInteractions(graphEmailService);
    }

    // ===== Dự án đóng, chữ nguyên văn, link từ Lịch =====

    @Test
    void closedProjectIsReadOnly() throws Exception {
        save("dnmem", "DnTruocKhiDong", "", "");
        projects.setClosed(id, true, "dnpo", false);

        assertThat(html("dnmem", tab())).contains("DnTruocKhiDong", "Dự án đã đóng")
                .doesNotContain("name=\"blocker\"", "Chưa ghi (", "chưa được lưu");
        Map<String, Object> refused = save("dnmem", "DnSauKhiDong", "", "DnVuongDangGo")
                .andExpect(flash().attributeExists("errorMessage")).andReturn().getFlashMap();
        assertThat(html("dnmem", tab().flashAttrs(refused))).contains("chưa được lưu", "DnSauKhiDong", "DnVuongDangGo")
                .doesNotContain("name=\"blocker\"");
        assertThat(notes.findByProjectIdAndNoteDate(id, TODAY)).extracting(WorkDailyNote::getDone).containsExactly("DnTruocKhiDong");
    }

    @Test
    void userTextIsShownLiterally() throws Exception {
        save("dnmem", "<script>alert(1)</script>", "dòng 1\r\ndòng 2", "</textarea><b>đậm</b>");

        String page = html("dnmem", tab());
        assertThat(page).contains("&lt;script&gt;alert(1)&lt;/script&gt;", "dòng 1\ndòng 2", "&lt;/textarea&gt;&lt;b&gt;đậm&lt;/b&gt;")
                .doesNotContain("<script>alert(1)", "<b>đậm</b>");
    }

    @Test
    void dailyMeetingOnCalendarLinksToThisTab() throws Exception {
        LocalDateTime at = TODAY.plusDays(1).atTime(9, 0);
        meetings.create(id, new WorkMeetingService.Form(WorkMeeting.Type.DAILY, "DnHopSang", at, 15,
                WorkMeeting.Repeat.NONE, null, null, null, null, null), "dnpo");

        String page = html("dnmem", get("/work-reports").param("view", "calendar"));
        assertThat(page).contains("data-meet-link=\"daily\"", "\"daily\":true").doesNotContain("\"daily\":false");

        meetings.create(id, new WorkMeetingService.Form(WorkMeeting.Type.REVIEW, "DnHopReview", at.plusHours(1), 30,
                WorkMeeting.Repeat.NONE, null, null, null, null, null), "dnpo");
        assertThat(html("dnmem", get("/work-reports").param("view", "calendar"))).contains("\"daily\":true", "\"daily\":false");

        projects.setClosed(id, true, "dnpo", false);
        assertThat(html("dnmem", get("/work-reports").param("view", "calendar"))).contains("DnHopSang", "\"daily\":false")
                .doesNotContain("\"daily\":true");
    }
}

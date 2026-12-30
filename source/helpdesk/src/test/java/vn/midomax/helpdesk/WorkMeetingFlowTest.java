package vn.midomax.helpdesk;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Lịch họp qua trang thật: quyền, mail mời / đổi / huỷ, nhắc đúng một lần, tab Lịch, sprint bị xoá. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class WorkMeetingFlowTest {

    /** Thứ 2 tuần sau, 09:00: luôn ở tương lai. */
    private static final LocalDateTime MONDAY = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atTime(9, 0);

    @Autowired private MockMvc mockMvc;
    @Autowired private WorkProjectService projects;
    @Autowired private WorkSprintService sprints;
    @Autowired private WorkMeetingService service;
    @Autowired private WorkMeetingRepository meetings;
    @Autowired private WorkMeetingReminderScheduler reminders;
    @Autowired private WorkReportRepository reports;
    @Autowired private AppUserRepository users;
    @Autowired private NotificationRepository notifications;
    @Autowired private MailDispatcher mailDispatcher;
    @Autowired private WorkMailService workMailService;
    @Autowired private EntityManager em;
    @MockitoBean private GraphEmailService graphEmailService; // không bao giờ gọi Microsoft

    private Long id;

    @BeforeEach
    void setUp() {
        String[][] people = {{"zmpo", "Zm Lê Chủ"}, {"zmsm", "Zm Trần Điều"}, {"zmmem", "Zm Phạm Làm"}, {"zmout", "Zm Vũ Ngoài"}, {"zmnew", "Zm Hồ Mới"}};
        for (String[] p : people) users.save(new AppUser(p[0] + "@midomax.vn", p[1], "ROLE_USER"));
        id = projects.create("Zm Dự án", WorkProjectService.Charter.EMPTY, "zmpo", false).getId();
        projects.addMember(id, "zmsm", WorkProjectRole.SCRUM_MASTER, "zmpo", false);
        projects.addMember(id, "zmmem", WorkProjectRole.MEMBER, "zmpo", false);
        ReflectionTestUtils.setField(workMailService, "bulkDelayMs", 0L);
    }

    @AfterEach
    void tearDown() {
        mailDispatcher.awaitBulkMails();
        mailDispatcher.awaitTicketMails();
        ReflectionTestUtils.setField(workMailService, "enabled", true);
        ReflectionTestUtils.setField(workMailService, "bulkDelayMs", 2000L);
    }

    // ===== Đồ nghề =====

    private ResultActions as(String handle, String role, MockHttpServletRequestBuilder req) throws Exception {
        String email = handle + "@midomax.vn";
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + handle, "email", email, "preferred_username", email));
        ResultActions result = mockMvc.perform(req.with(oidcLogin().oidcUser(new DefaultOidcUser(
                List.of(new SimpleGrantedAuthority(role)), token, "preferred_username"))));
        mailDispatcher.awaitBulkMails();
        return result;
    }

    private ResultActions as(String handle, MockHttpServletRequestBuilder req) throws Exception {
        return as(handle, "ROLE_IT", req);
    }

    private String html(String handle, MockHttpServletRequestBuilder req) throws Exception {
        return as(handle, req).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private String base() {
        return "/work-reports/projects/" + id + "/meetings";
    }

    private MockHttpServletRequestBuilder form(String url, String title, LocalDateTime start) {
        return post(url).param("title", title).param("type", "DAILY").param("date", start.toLocalDate().toString())
                .param("time", start.toLocalTime().toString()).param("duration", "15");
    }

    private WorkMeetingService.Form data(String title, WorkMeeting.Repeat repeat, LocalDate until, Integer remind, Long sprintId) {
        return new WorkMeetingService.Form(WorkMeeting.Type.DAILY, title, MONDAY, 15, repeat, until, "Phòng 1", null, remind, sprintId);
    }

    private WorkMeeting single(String title) {
        return service.create(id, data(title, WorkMeeting.Repeat.NONE, null, 15, null), "zmsm");
    }

    private WorkMeeting only() {
        List<WorkMeeting> all = meetings.findByProjectIdInAndCancelledFalse(List.of(id));
        assertThat(all).hasSize(1);
        return all.get(0);
    }

    /** Nội dung .ics gửi cho người này (đúng một mail). */
    private String icsTo(String handle) {
        ArgumentCaptor<byte[]> file = ArgumentCaptor.forClass(byte[].class);
        verify(graphEmailService).sendEmailWithAttachment(eq(handle + "@midomax.vn"), anyString(), anyString(), eq("lich-hop.ics"),
                eq(WorkMeetingIcs.CONTENT_TYPE), file.capture());
        return new String(file.getValue(), StandardCharsets.UTF_8);
    }

    private String bodyTo(String handle) {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(graphEmailService).sendEmailWithAttachment(eq(handle + "@midomax.vn"), anyString(), body.capture(), anyString(), anyString(), any());
        return body.getValue();
    }

    /** Mail không kèm tệp lịch gửi cho người này (đúng một mail). */
    private String plainBodyTo(String handle) {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(graphEmailService).sendEmail(eq(handle + "@midomax.vn"), anyString(), body.capture());
        return body.getValue();
    }

    private long bells(String handle) {
        em.flush();
        return notifications.findTop20ByRecipientInOrderByCreatedAtDesc(List.of(handle)).size();
    }

    // ===== Đặt, sửa, huỷ và mail =====

    @Test
    void createInvitesEveryMemberOnceWithEscapedMail() throws Exception {
        as("zmsm", form(base(), "Họp <b>x</b>\r\nz", MONDAY).param("repeat", "WEEKDAYS").param("repeatUntil", MONDAY.toLocalDate().plusDays(11).toString())
                .param("location", "https://teams.microsoft.com/l/1?a=1&b=2").param("agenda", "<script>1</script>\nDòng 2").param("remind", "15"))
                .andExpect(redirectedUrl("/work-reports/projects/" + id + "?tab=meetings")).andExpect(flash().attributeExists("successMessage"));
        WorkMeeting m = only();
        assertThat(m.getTitle()).isEqualTo("Họp <b>x</b> z");
        for (String h : new String[]{"zmpo", "zmsm", "zmmem"}) {
            assertThat(icsTo(h)).contains("UID:work-meeting-" + m.getId() + "@", "SEQUENCE:0", "BYDAY=MO,TU,WE,TH,FR", "STATUS:CONFIRMED");
        }
        verifyNoMoreInteractions(graphEmailService);
        assertThat(bodyTo("zmmem")).contains("&lt;b&gt;x&lt;/b&gt;", "&lt;script&gt;1&lt;/script&gt;<br>Dòng 2", "Zm Trần Điều", "a=1&amp;b=2",
                "Mở tệp đính kèm để thêm vào lịch Outlook", "Thứ 2 đến thứ 6", "/work-reports/meetings/" + m.getId())
                .doesNotContain("<script>", "<b>x", "zmsm");
        assertThat(bells("zmmem")).isEqualTo(1);
        assertThat(bells("zmsm")).isZero(); // người đặt không cần chuông
        assertThat(bells("zmout")).isZero();
    }

    @Test
    void changingTimeTellsEveryoneButAgendaDoesNot() throws Exception {
        WorkMeeting m = single("Zm Họp");
        String url = base() + "/" + m.getId() + "/update";
        as("zmpo", form(url, "Zm Tên mới", MONDAY).param("repeat", "NONE").param("location", "Phòng 1").param("agenda", "Mới").param("version", "0"))
                .andExpect(flash().attribute("successMessage", org.hamcrest.Matchers.containsString("không báo lại")));
        verifyNoInteractions(graphEmailService);
        assertThat(only().getVersion()).isEqualTo(1);

        as("zmpo", form(url, "Zm Tên mới", MONDAY.plusHours(1)).param("repeat", "NONE").param("location", "Phòng 1").param("version", "1"));
        assertThat(icsTo("zmmem")).contains("SEQUENCE:2", "T100000", "ORGANIZER;CN=\"Midomax IT Portal\":mailto:");
        assertThat(bodyTo("zmpo")).contains("ĐÃ ĐỔI LỊCH HỌP", "10:00–10:15", "Mở tệp đính kèm để cập nhật", "xoá lịch cũ.");
        verify(graphEmailService, times(3)).sendEmailWithAttachment(any(), any(), any(), any(), any(), any());
    }

    @Test
    void cancelTellsEveryoneAndRemovedMembersHearNothing() throws Exception {
        WorkMeeting m = single("Zm Họp");
        projects.removeMember(id, "zmmem", "zmpo", false);
        as("zmsm", post(base() + "/" + m.getId() + "/cancel")).andExpect(flash().attributeExists("successMessage"));
        assertThat(plainBodyTo("zmpo")).contains("ĐÃ HUỶ HỌP", "tab=meetings", "tự xoá khỏi lịch.").doesNotContain("đính kèm", "cả chuỗi");
        plainBodyTo("zmsm");
        verifyNoMoreInteractions(graphEmailService); // không tệp lịch nào, người đã ra khỏi dự án không nhận gì
        as("zmsm", post(base() + "/" + m.getId() + "/cancel")).andExpect(flash().attribute("errorMessage", "Cuộc họp này đã bị huỷ."));
    }

    @Test
    void cancellingSeriesSaysToDeleteTheWholeSeries() throws Exception {
        WorkMeeting m = service.create(id, data("Zm Chuỗi", WorkMeeting.Repeat.WEEKLY, MONDAY.toLocalDate().plusDays(14), null, null), "zmpo");
        as("zmpo", post(base() + "/" + m.getId() + "/cancel"));
        assertThat(plainBodyTo("zmmem")).contains("tự xoá khỏi lịch, nhớ chọn xoá cả chuỗi.");
    }

    @Test
    void staleFormIsRefusedAndKeepsText() throws Exception {
        WorkMeeting m = single("Zm Họp");
        String url = base() + "/" + m.getId() + "/update";
        assertThat(html("zmpo", tab())).contains("name=\"version\" value=\"0\"");
        as("zmsm", form(url, "Zm Họp", MONDAY.plusHours(1)).param("repeat", "NONE").param("version", "0"))
                .andExpect(flash().attributeExists("successMessage"));
        clearInvocations(graphEmailService);
        as("zmpo", form(url, "Zm Cũ", MONDAY).param("repeat", "NONE").param("version", "0"))
                .andExpect(flash().attribute("errorMessage", org.hamcrest.Matchers.containsString("Có người vừa sửa")))
                .andExpect(flash().attribute("meetingForm", org.hamcrest.Matchers.hasEntry("title", "Zm Cũ")));
        as("zmpo", form(url, "Zm Cũ", MONDAY).param("repeat", "NONE")).andExpect(flash().attributeExists("errorMessage")); // thiếu version
        assertThat(only().getTitle()).isEqualTo("Zm Họp");
        assertThat(only().getStartAt()).isEqualTo(MONDAY.plusHours(1));
        verifyNoInteractions(graphEmailService);
    }

    /** Sửa chuỗi họp hằng ngày 09:00 (từ thứ 2) lúc now, sang giờ mới; trả về buổi tới. */
    private LocalDateTime moveDaily(LocalDateTime now, int hour, LocalDate until) {
        WorkMeeting m = service.create(id, data("Zm Daily", WorkMeeting.Repeat.WEEKDAYS, until, 15, null), "zmpo");
        WorkMeetingService.Form f = new WorkMeetingService.Form(WorkMeeting.Type.DAILY, "Zm Daily", MONDAY.withHour(hour), 15,
                WorkMeeting.Repeat.WEEKDAYS, until, "Phòng 1", null, 15, null);
        return WorkMeetingOccurrences.next(service.update(id, m.getId(), 0, f, "zmpo", now).meeting(), now);
    }

    @Test
    void movingDailyAfterTodaysSessionStartsFromTheNextOne() {
        LocalDate friday = MONDAY.toLocalDate().plusDays(4);
        LocalDateTime tuesday = MONDAY.plusDays(1);
        assertThat(moveDaily(tuesday.withHour(10), 14, friday)).isEqualTo(tuesday.plusDays(1).withHour(14));
        reminders.remindDue(tuesday.withHour(13).withMinute(50));
        verifyReminders(0);
        reminders.remindDue(tuesday.plusDays(1).withHour(13).withMinute(50));
        verifyReminders(3);
        // Thứ 6 đã họp: sang thứ 2, không rơi vào cuối tuần
        assertThat(moveDaily(MONDAY.plusDays(4).withHour(10), 14, friday.plusDays(7))).isEqualTo(MONDAY.plusDays(7).withHour(14));
        // Buổi hôm nay chưa họp, hoặc giờ mới cũng đã qua: giữ ngày đầu của chuỗi
        assertThat(moveDaily(tuesday.withHour(8), 14, friday)).isEqualTo(tuesday.withHour(14));
        assertThat(moveDaily(tuesday.withHour(10), 8, friday)).isEqualTo(tuesday.plusDays(1).withHour(8));
        assertThatThrownBy(() -> moveDaily(MONDAY.plusDays(4).withHour(10), 14, friday)).hasMessageContaining("ngày cuối muộn hơn");
    }

    @Test
    void longProjectNameStillRingsWelcomeBell() throws Exception {
        WorkProject p = projects.create("Zm " + "tên rất dài ".repeat(16).trim(), WorkProjectService.Charter.EMPTY, "zmpo", false);
        WorkProject renamed = projects.find(p.getId());
        renamed.setName("Z".repeat(255));
        Long old = id;
        id = p.getId();
        service.create(id, data("Zm Họp", WorkMeeting.Repeat.NONE, null, 15, null), "zmpo");
        em.flush();
        as("zmpo", post("/work-reports/projects/" + id + "/members").param("handle", "zmnew").param("role", "MEMBER"));
        em.flush();
        assertThat(notifications.findTop20ByRecipientInOrderByCreatedAtDesc(List.of("zmnew")))
                .anySatisfy(n -> assertThat(n.getTitle()).startsWith("🗓️ Lịch họp của dự án").endsWith("…").hasSizeLessThanOrEqualTo(255));
        id = old;
    }

    @Test
    void newMemberGetsUpcomingMeetingsOnly() throws Exception {
        WorkMeeting m = single("Zm Còn");
        WorkMeeting old = single("Zm Xong");
        old.setStartAt(LocalDateTime.now().minusDays(2));
        service.cancel(id, single("Zm Huỷ").getId(), "zmpo");
        em.flush();
        as("zmpo", post("/work-reports/projects/" + id + "/members").param("handle", "zmnew").param("role", "MEMBER"));
        assertThat(icsTo("zmnew")).contains("UID:work-meeting-" + m.getId() + "@");
        verifyNoMoreInteractions(graphEmailService); // không ai khác, không cuộc họp nào khác
        assertThat(bells("zmnew")).isEqualTo(2); // vào dự án + lịch họp
    }

    @Test
    void flagOffLeavesOnlyBells() throws Exception {
        ReflectionTestUtils.setField(workMailService, "enabled", false);
        as("zmpo", form(base(), "Zm Họp", MONDAY).param("repeat", "NONE").param("remind", "15"));
        reminders.remindDue(MONDAY.minusMinutes(5));
        mailDispatcher.awaitBulkMails();
        mailDispatcher.awaitTicketMails();
        verifyNoInteractions(graphEmailService);
        assertThat(bells("zmmem")).isEqualTo(2);
    }

    // ===== Quyền và luật =====

    @Test
    void onlyManagersWrite() throws Exception {
        WorkMeeting m = single("Zm Họp");
        for (String who : new String[]{"zmmem", "zmout"}) {
            as(who, form(base(), "x", MONDAY).param("repeat", "NONE")).andExpect(status().isForbidden());
            as(who, form(base() + "/" + m.getId() + "/update", "x", MONDAY).param("repeat", "NONE")).andExpect(status().isForbidden());
            as(who, post(base() + "/" + m.getId() + "/cancel")).andExpect(status().isForbidden());
        }
        as("zmout", "ROLE_ADMIN", form(base(), "x", MONDAY).param("repeat", "NONE")).andExpect(status().isForbidden());

        Long other = projects.create("Zm Khác", WorkProjectService.Charter.EMPTY, "zmout", false).getId();
        as("zmout", post("/work-reports/projects/" + other + "/meetings/" + m.getId() + "/cancel")).andExpect(status().isNotFound());
        Long foreign = sprints.create(other, new WorkSprintService.Form("Zm S", null, null, null), "zmout").getId();
        assertThatThrownBy(() -> service.create(id, data("x", WorkMeeting.Repeat.NONE, null, null, foreign), "zmpo")).hasMessageContaining("Sprint đã chọn");
        projects.setClosed(id, true, "zmpo", false);
        assertThatThrownBy(() -> single("x")).hasMessageContaining("Dự án đã đóng");
        verifyNoInteractions(graphEmailService);
    }

    @Test
    void invalidSchedulesAreRefusedAndFormKeepsText() throws Exception {
        LocalDate day = MONDAY.toLocalDate();
        assertThatThrownBy(() -> service.create(id, data("x", WorkMeeting.Repeat.WEEKLY, null, null, null), "zmpo")).hasMessageContaining("ngày cuối");
        assertThatThrownBy(() -> service.create(id, data("x", WorkMeeting.Repeat.WEEKLY, day.minusDays(1), null, null), "zmpo")).hasMessageContaining("trở đi");
        assertThatThrownBy(() -> service.create(id, data("x", WorkMeeting.Repeat.WEEKLY, day.plusMonths(7), null, null), "zmpo")).hasMessageContaining("6 tháng");
        assertThatThrownBy(() -> service.create(id, data(" ", WorkMeeting.Repeat.NONE, null, null, null), "zmpo")).hasMessageContaining("đặt tên");
        String saturday = day.minusDays(2).isAfter(LocalDate.now()) ? day.minusDays(2).toString() : day.plusDays(5).toString();
        as("zmpo", post(base()).param("title", "Zm cuối tuần").param("type", "DAILY").param("date", saturday).param("time", "09:00")
                .param("duration", "15").param("repeat", "WEEKDAYS").param("repeatUntil", day.plusDays(20).toString()))
                .andExpect(flash().attribute("errorMessage", org.hamcrest.Matchers.containsString("ngày làm việc")))
                .andExpect(flash().attributeExists("meetingForm"));
        as("zmpo", form(base(), "Zm quá khứ", LocalDateTime.now().minusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0)).param("repeat", "NONE"))
                .andExpect(flash().attribute("errorMessage", org.hamcrest.Matchers.containsString("đã qua")));
        as("zmpo", post(base()).param("title", "x").param("type", "DAILY").param("date", day.toString()).param("time", "25:99").param("duration", "15").param("repeat", "NONE"))
                .andExpect(flash().attribute("errorMessage", org.hamcrest.Matchers.containsString("Giờ họp")));
        assertThat(meetings.findByProjectIdInAndCancelledFalse(List.of(id))).isEmpty();
        verifyNoInteractions(graphEmailService);

        String page = html("zmpo", tab().flashAttr("errorMessage", "Sai giờ").flashAttr("meetingForm", Map.of("key", "new", "title", "Đang gõ dở")));
        assertThat(page).containsOnlyOnce("data-wp-open=\"true\"").contains("value=\"Đang gõ dở\"");
    }

    // ===== Nhắc họp =====

    /** Mail nhắc đi làn mail ticket. */
    private void verifyReminders(int count) {
        mailDispatcher.awaitTicketMails();
        verify(graphEmailService, times(count)).sendEmail(any(), org.mockito.ArgumentMatchers.contains("Sắp họp lúc"), any());
    }

    @Test
    void eachOccurrenceIsRemindedExactlyOnce() {
        service.create(id, data("Zm Hằng ngày", WorkMeeting.Repeat.WEEKDAYS, MONDAY.toLocalDate().plusDays(4), 15, null), "zmpo");
        reminders.remindDue(MONDAY.minusMinutes(16));
        verifyReminders(0);
        reminders.remindDue(MONDAY.minusMinutes(15));
        reminders.remindDue(MONDAY.minusMinutes(14));
        reminders.remindDue(MONDAY.minusMinutes(14));
        verifyReminders(3); // ba thành viên, mỗi người một mail
        assertThat(bells("zmmem")).isEqualTo(1);
        reminders.remindDue(MONDAY.plusDays(1).minusMinutes(1));
        verifyReminders(6);
        reminders.remindDue(MONDAY.plusDays(5).minusMinutes(5)); // thứ 7
        verifyReminders(6);
        verify(graphEmailService, never()).sendEmailWithAttachment(any(), any(), any(), any(), any(), any());
    }

    @Test
    void remindersDoNotWaitForBulkMails() {
        single("Zm Họp");
        java.util.concurrent.CountDownLatch bulkDone = new java.util.concurrent.CountDownLatch(1);
        mailDispatcher.submitBulk("đợt gửi bảng công đang chạy", () -> {
            try {
                bulkDone.await(30, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        try {
            reminders.remindDue(MONDAY.minusMinutes(5));
            verifyReminders(3);
        } finally {
            bulkDone.countDown();
        }
    }

    @Test
    void expiredReminderIsDroppedWithALogLine(CapturedOutput output) {
        workMailService.sendUrgent(List.of("zmmem"), "[Lịch họp] Zm Trễ", "x", LocalDateTime.now().minusMinutes(1));
        mailDispatcher.awaitTicketMails();
        verifyNoInteractions(graphEmailService);
        assertThat(output.getAll()).containsPattern("WARN.*WorkMailService.*zmmem@midomax\\.vn");
    }

    @Test
    void noReminderAfterStartCancelOrProjectClosed() {
        WorkMeeting m = single("Zm Họp");
        reminders.remindDue(MONDAY); // đã bắt đầu
        reminders.remindDue(MONDAY.plusMinutes(1));
        service.create(id, data("Zm Không nhắc", WorkMeeting.Repeat.NONE, null, null, null), "zmpo");
        projects.setClosed(id, true, "zmpo", false);
        reminders.remindDue(MONDAY.minusMinutes(5));
        projects.setClosed(id, false, "zmpo", false);
        service.cancel(id, m.getId(), "zmpo");
        reminders.remindDue(MONDAY.minusMinutes(5));
        verifyReminders(0);
    }

    @Test
    void movedMeetingIsRemindedAgainAndOneBrokenMeetingDoesNotStopOthers() {
        WorkMeeting broken = single("Zm Hỏng");
        broken.setRepeatRule(WorkMeeting.Repeat.WEEKLY); // thiếu ngày cuối: dựng mail sẽ lỗi
        meetings.saveAndFlush(broken);
        WorkMeeting m = single("Zm Tốt");
        reminders.remindDue(MONDAY.minusMinutes(5));
        verifyReminders(3);
        WorkMeetingService.Form later = new WorkMeetingService.Form(WorkMeeting.Type.DAILY, "Zm Tốt", MONDAY.plusHours(2), 15,
                WorkMeeting.Repeat.NONE, null, null, null, 15, null);
        assertThat(service.update(id, m.getId(), m.getVersion(), later, "zmpo").rescheduled()).isTrue();
        reminders.remindDue(MONDAY.plusHours(2).minusMinutes(5));
        verifyReminders(6);
    }

    // ===== Trang dự án và tab Lịch =====

    private MockHttpServletRequestBuilder tab() {
        return get("/work-reports/projects/" + id).param("tab", "meetings");
    }

    @Test
    void meetingsTabForEachRole() throws Exception {
        WorkMeeting m = service.create(id, new WorkMeetingService.Form(WorkMeeting.Type.REVIEW, "Zm <i>Review</i>", MONDAY, 60, WorkMeeting.Repeat.NONE,
                null, "https://teams.microsoft.com/x", "Nội dung", 30, null), "zmsm");
        String po = html("zmpo", tab());
        assertThat(po).contains("Đặt lịch họp", "Zm &lt;i&gt;Review&lt;/i&gt;", "09:00–10:00", "Vào họp", "rel=\"noopener noreferrer\"", "Nhắc trước 30 phút",
                "Zm Trần Điều", "wpMeetingEdit" + m.getId(), "Huỷ họp", "1 tiếng rưỡi", "4 tiếng").doesNotContain("<i>Review");
        String mem = html("zmmem", tab());
        assertThat(mem).contains("Vào họp", "09:00–10:00").doesNotContain("wpMeetingNew", "wpMeetingEdit", "Huỷ họp");
        for (String page : new String[]{po, mem}) {
            String main = page.substring(page.indexOf("id=\"main-content\""));
            assertThat(main).doesNotContain("zmsm", "zmmem");
        }
        String admin = as("zmout", "ROLE_ADMIN", tab()).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(admin).contains("không xem được lịch họp").doesNotContain("Review", "wpMeetingNew");
        assertThat(po).contains("Dự án còn 1 lịch họp sắp tới", "vào tab Lịch họp huỷ các lịch này trước");
        assertThat(admin).contains("Dự án còn 1 lịch họp sắp tới", "nhờ Product Owner hoặc Scrum Master huỷ");
        assertThat(mem).doesNotContain("Đóng dự án này?");
        projects.setClosed(id, true, "zmpo", false);
        assertThat(html("zmpo", tab())).contains("Dự án đã đóng: không đặt thêm").doesNotContain("wpMeetingNew", "Huỷ họp");
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> events(String who, String... params) throws Exception {
        MockHttpServletRequestBuilder req = get("/work-reports").param("view", "calendar");
        for (int i = 0; i < params.length; i += 2) req.param(params[i], params[i + 1]);
        return (List<Map<String, Object>>) as(who, req).andExpect(status().isOk()).andReturn().getModelAndView().getModel().get("meetingEvents");
    }

    @Test
    void calendarShowsOwnProjectsAndFollowsFilters() throws Exception {
        Long sprint = sprints.create(id, new WorkSprintService.Form("Zm Chặng", null, null, null), "zmpo").getId();
        service.create(id, data("Zm Chung", WorkMeeting.Repeat.WEEKDAYS, MONDAY.toLocalDate().plusDays(4), null, null), "zmpo");
        service.create(id, data("Zm <!--<script></script><b>", WorkMeeting.Repeat.NONE, null, null, sprint), "zmpo");
        assertThat(events("zmmem")).hasSize(6).allSatisfy(e -> {
            assertThat(e.get("id").toString()).matches("meeting-\\d+-\\d{12}");
            assertThat(e.get("editable")).isEqualTo(false);
        });
        assertThat(events("zmmem", "sprint", sprint.toString())).extracting(e -> e.get("title")).containsExactly("Zm <!--<script></script><b>");
        assertThat(events("zmmem", "assignee", "zmpo", "status", "COMPLETED")).hasSize(6); // lọc người / trạng thái không ẩn cuộc họp
        assertThat(events("zmmem", "project", "ZM dự án")).hasSize(6);
        assertThat(events("zmmem", "project", "Dự án khác")).isEmpty();
        assertThat(events("zmout")).isEmpty();

        String page = html("zmmem", get("/work-reports").param("view", "calendar"));
        String json = page.substring(page.indexOf("window.wrMeetingEvents"), page.indexOf("id=\"wrMeetingModal\""));
        assertThat(json).contains("Zm Lê Chủ", "Zm Phạm Làm", "Zm Chặng", "Zm \\u003C!--\\u003Cscript\\u003E")
                .doesNotContain("<!--<script", "\"zmmem", "\"zmpo", "\"zmsm");
        assertThat(json).containsPattern("wrMeetingEvents = \\[\\{.*}];").containsPattern("wrMeetingDetails = \\{.*}};"); // không sót giá trị mẫu
        assertThat(page).contains("Buổi họp dự án");
        String outside = as("zmout", "ROLE_ADMIN", get("/work-reports").param("view", "calendar")).andReturn().getResponse().getContentAsString();
        assertThat(outside).contains("wrCalendarEvents = [];", "wrMeetingEvents = [];", "wrMeetingDetails = {};").doesNotContain("Zm Chung");
    }

    @Test
    void linkOpensNextOccurrenceAndRefusesOutsiders() throws Exception {
        WorkMeeting m = single("Zm Họp");
        String key = WorkMeetingCalendarModel.eventKey(m, MONDAY);
        as("zmmem", get("/work-reports/meetings/" + m.getId())).andExpect(redirectedUrl("/work-reports?view=calendar&meeting=" + key));
        assertThat(events("zmmem")).extracting(e -> e.get("id")).containsExactly(key);
        for (String role : new String[]{"ROLE_IT", "ROLE_ADMIN"}) {
            as("zmout", role, get("/work-reports/meetings/" + m.getId())).andExpect(redirectedUrl("/work-reports?view=calendar"))
                    .andExpect(flash().attribute("openTaskError", org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Zm"))));
        }
        service.cancel(id, m.getId(), "zmpo");
        as("zmmem", get("/work-reports/meetings/" + m.getId())).andExpect(flash().attribute("openTaskError", org.hamcrest.Matchers.containsString("đã bị huỷ")));
        assertThat(events("zmmem")).isEmpty();
    }

    @Test
    void deletingSprintKeepsMeeting() {
        Long sprint = sprints.create(id, new WorkSprintService.Form("Zm Chặng", null, null, null), "zmpo").getId();
        Long meeting = service.create(id, data("Zm Họp", WorkMeeting.Repeat.NONE, null, null, sprint), "zmpo").getId();
        sprints.delete(id, sprint, "zmpo");
        em.clear();
        assertThat(meetings.findById(meeting).orElseThrow().getSprintId()).isNull();
    }

    // ===== Form tạo việc đầy đủ khi đang lọc sprint (phase 04) =====

    @Test
    void fullCreateFormPutsNewTaskIntoFilteredSprint() throws Exception {
        Long sprint = sprints.create(id, new WorkSprintService.Form("Zm Chặng", null, null, null), "zmpo").getId();
        assertThat(html("zmmem", get("/work-reports").param("view", "list").param("sprint", sprint.toString())))
                .contains("name=\"sprintId\" value=\"" + sprint + "\"", "Việc này sẽ vào sprint");
        assertThat(html("zmmem", get("/work-reports").param("view", "list"))).doesNotContain("Việc này sẽ vào sprint", "name=\"sprintId\"");

        create("zmmem", "Zm Vào", "Zm Dự án", sprint, null);
        create("zmmem", "Zm Dự án khác", "Zm Khác", sprint, null);
        create("zmout", "Zm Người ngoài", "Zm Dự án", sprint, null);
        Long parent = byTitle("Zm Vào").getId();
        create("zmmem", "Zm Con", "Zm Dự án", sprint, parent);
        assertThat(byTitle("Zm Vào").getSprintId()).isEqualTo(sprint);
        for (String t : new String[]{"Zm Dự án khác", "Zm Người ngoài", "Zm Con"}) assertThat(byTitle(t).getSprintId()).as(t).isNull();
    }

    private void create(String who, String title, String project, Long sprint, Long parent) throws Exception {
        MockHttpServletRequestBuilder req = post("/work-reports/create").param("taskTitle", title).param("projectName", project).param("sprintId", sprint.toString());
        if (parent != null) req.param("parentId", parent.toString());
        as(who, req).andExpect(status().is3xxRedirection());
    }

    private WorkReport byTitle(String title) {
        return reports.findAll().stream().filter(r -> title.equals(r.getTaskTitle())).findFirst().orElseThrow();
    }
}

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
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Đơn "Làm việc online" — loại đơn thứ ba bên cạnh nghỉ phép và bổ sung công.
 * Quy định công ty: mỗi ngày online được ghi nhận 0,5 ngày công.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AttendanceOnlineRequestTest {

    private static final String EMAIL = "online.regress@midomax.vn";
    private static final String CODE = "9901";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private AttendanceService attendanceService;

    private DefaultOidcUser requester() {
        OidcIdToken idToken = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "s", "name", "Nguoi Lam Online", "email", EMAIL));
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_USER")), idToken, "name");
    }

    private DefaultOidcUser admin() {
        OidcIdToken idToken = new OidcIdToken("t", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "s", "name", "Nhan Su", "email", "online.hr@midomax.vn"));
        return new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), idToken, "name");
    }

    /**
     * Người duyệt phải có hàng trong app_users: controller tra AppUser theo email rồi mới
     * xét quyền, chỉ có authority ROLE_ADMIN trong token là chưa đủ.
     */
    private void newHr() {
        appUserRepository.save(new AppUser("online.hr@midomax.vn", "Nhan Su", "ROLE_ADMIN"));
    }

    /** Người gửi đơn phải có mã chấm công, nếu không controller chặn ngay từ đầu. */
    private AppUser newRequester() {
        AppUser u = new AppUser(EMAIL, "Nguoi Lam Online", "ROLE_USER");
        u.setEmployeeCode(CODE);
        u.setDepartment("ITD");
        return appUserRepository.save(u);
    }

    private void submitOnline(LocalDate from, LocalDate to) throws Exception {
        mockMvc.perform(post("/attendance/my/request")
                        .with(oidcLogin().oidcUser(requester())).with(csrf())
                        .param("type", "ONLINE")
                        .param("date", from.toString())
                        .param("toDateStr", to.toString())
                        .param("reason", "Lam viec online tai nha"))
                .andExpect(status().is3xxRedirection());
    }

    private LeaveRequest saved() {
        List<LeaveRequest> all = leaveRequestRepository.findByEmployeeCodeAndRequestDateBetween(
                CODE, LocalDate.now().minusYears(1), LocalDate.now().plusYears(1));
        assertThat(all).hasSize(1);
        return all.get(0);
    }

    @Test
    void motNgayOnlineTinhNuaCong() throws Exception {
        newRequester();
        LocalDate day = LocalDate.now().plusDays(3);

        submitOnline(day, day);

        LeaveRequest r = saved();
        assertThat(r.getType()).isEqualTo(LeaveRequest.TYPE_ONLINE);
        assertThat(r.isOnline()).isTrue();
        assertThat(r.getTotalDays()).isEqualTo(0.5);
        assertThat(r.getStatus()).isEqualTo(LeaveRequest.ST_PENDING);
        assertThat(r.getTypeLabel()).isEqualTo("Làm việc online");
        // Đơn online không mang loại phép / số thời gian của hai mẫu đơn kia
        assertThat(r.getLeaveType()).isNull();
        assertThat(r.getDuration()).isNull();
    }

    @Test
    void nhieuNgayOnlineCongDonNuaCongMoiNgay() throws Exception {
        newRequester();
        LocalDate from = LocalDate.now().plusDays(10);

        submitOnline(from, from.plusDays(3)); // 4 ngày

        assertThat(saved().getTotalDays()).isEqualTo(2.0);
    }

    /** Đơn online đã duyệt phủ lên kết quả máy chấm công: luôn 0,5 công, xoá phạt trễ/về sớm. */
    @Test
    void donOnlineDaDuyetApNuaCongBoQuaMayChamCong() {
        LeaveRequest req = new LeaveRequest();
        req.setType(LeaveRequest.TYPE_ONLINE);
        req.setStatus(LeaveRequest.ST_APPROVED);

        AttendanceRecord record = new AttendanceRecord();
        record.setEmployeeCode(CODE);
        record.setWorkDays(1.0);          // máy chấm đủ công
        record.setLateMinutes(25);
        record.setEarlyMinutes(10);
        record.setStatus(AttendanceRecord.ST_LATE);

        attendanceService.applyApprovedRequest(record, req);

        assertThat(record.getWorkDays()).isEqualTo(0.5);
        assertThat(record.getStatus()).isEqualTo(AttendanceRecord.ST_ONLINE);
        assertThat(record.getLateMinutes()).isZero();
        assertThat(record.getEarlyMinutes()).isZero();
    }

    /** Đơn nghỉ phép vẫn 1 công — nhánh online không được làm hỏng quy tắc cũ. */
    @Test
    void donNghiPhepVanGiuNguyenMotCong() {
        LeaveRequest req = new LeaveRequest();
        req.setType(LeaveRequest.TYPE_LEAVE);
        req.setStatus(LeaveRequest.ST_APPROVED);

        AttendanceRecord record = new AttendanceRecord();
        record.setWorkDays(0.0);
        record.setStatus(AttendanceRecord.ST_ABSENT);

        attendanceService.applyApprovedRequest(record, req);

        assertThat(record.getWorkDays()).isEqualTo(1.0);
        assertThat(record.getStatus()).isEqualTo(AttendanceRecord.ST_LEAVE);
    }

    /** Lịch cá nhân phải render được nút chọn loại đơn online và badge trạng thái. */
    @Test
    void lichCaNhanCoNutDonOnline() throws Exception {
        newRequester();

        String html = mockMvc.perform(get("/attendance/my").with(oidcLogin().oidcUser(requester())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html)
                .contains("data-type=\"ONLINE\"")
                .contains("Làm việc online")
                .contains("st-online");
    }

    /** Trang duyệt đơn: badge riêng + cột tổng kết công online. */
    @Test
    void trangDuyetDonHienCotCongOnline() throws Exception {
        newHr();
        newRequester();
        LocalDate day = LocalDate.now().plusDays(5);
        submitOnline(day, day);

        String html = mockMvc.perform(get("/attendance/requests").with(oidcLogin().oidcUser(admin())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html)
                .contains("Công làm việc online")
                .contains("Làm việc online")
                .contains("0,5 công mỗi ngày");
    }

    /** Phiếu xem trên màn hình dùng đúng mẫu đơn online, không phải mẫu bổ sung công. */
    @Test
    void phieuOnlineDungMauRieng() throws Exception {
        newHr();
        newRequester();
        LocalDate day = LocalDate.now().plusDays(7);
        submitOnline(day, day);

        String html = mockMvc.perform(get("/attendance/requests/" + saved().getId() + "/view")
                        .with(oidcLogin().oidcUser(admin())))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(html)
                .contains("ĐƠN ĐĂNG KÝ LÀM VIỆC ONLINE")
                .contains("0,5 ngày công")
                .doesNotContain("GIẤY BỔ SUNG THÔNG TIN CHẤM CÔNG");
    }

    /** File .docx tải về phải sinh được và mang tên riêng của đơn online. */
    @Test
    void taiDuocFileWordDonOnline() throws Exception {
        newHr();
        newRequester();
        LocalDate day = LocalDate.now().plusDays(9);
        submitOnline(day, day);

        mockMvc.perform(get("/attendance/requests/" + saved().getId() + "/file")
                        .with(oidcLogin().oidcUser(admin())))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Content-Disposition",
                                org.hamcrest.Matchers.containsString("DonLamViecOnline")));
    }
}

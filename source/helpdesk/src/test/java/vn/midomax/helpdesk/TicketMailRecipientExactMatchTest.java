package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Mail chỉ gửi khi biết CHẮC người nhận: khớp đúng cả chuỗi, không đoán theo một phần tên. */
@SpringBootTest
@Transactional
class TicketMailRecipientExactMatchTest {

    @Autowired private EmailService emailService;
    @Autowired private MailDispatcher mailDispatcher;
    @Autowired private TicketServiceImpl ticketService;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private NotificationRepository notificationRepository;
    @MockitoBean private GraphEmailService graphEmailService;

    private void user(String email, String fullName) {
        appUserRepository.save(new AppUser(email, fullName, "ROLE_USER"));
    }

    private void employee(String code, String fullName, String companyEmail, String personalEmail) {
        Employee e = new Employee();
        e.setEmployeeCode(code);
        e.setFullName(fullName);
        e.setCompanyEmail(companyEmail);
        e.setPersonalEmail(personalEmail);
        employeeRepository.save(e);
    }

    @Test
    void tenChuaChuoiConCuaBietDanhKhongGuiNhamNguoi() {
        for (String name : List.of("Nguyễn Văn Tính", "Hoàng Kim Ngân", "Trần Hùng", "Lê Bảo Trinh Zq", "Admin Kho Zq")) {
            assertThat(emailService.resolveEmail(name)).as(name).isNull();
        }
    }

    @Test
    void bietDanhVaEmailKhopCaChuoi() {
        Map<String, String> expected = Map.of("tin", "tinnt@midomax.vn", " Tín ", "tinnt@midomax.vn",
                "KIM", "Kim@midomax.vn", "Hưng", "hung@midomax.vn", "bao", "bao@midomax.vn",
                "trinh", "trinh@midomax.vn", "Quản trị viên", "it01@midomax.vn", "ai.do@midomax.vn", "ai.do@midomax.vn");
        expected.forEach((name, email) -> assertThat(emailService.resolveEmail(name)).as(name).isEqualTo(email));
        assertThat(emailService.resolveEmail(null)).isNull();
        assertThat(emailService.resolveEmail("  ")).isNull();
    }

    @Test
    void khopDungHoTenTienToEmailVaMaNhanVien() {
        user("zqexact.an@midomax.vn", "Zq Phạm Thị An");
        employee("ZQ9001", "Zq Đỗ Văn Bình", "zqexact.binh@midomax.vn", null);
        employee("ZQ9002", "Zq Vũ Thị Cúc", "", "zqexact.cuc@gmail.com");

        assertThat(emailService.resolveEmail("zq phạm thị an")).isEqualTo("zqexact.an@midomax.vn");
        assertThat(emailService.resolveEmail("ZQEXACT.AN")).isEqualTo("zqexact.an@midomax.vn");
        assertThat(emailService.resolveEmail("Zq Đỗ Văn Bình")).isEqualTo("zqexact.binh@midomax.vn");
        assertThat(emailService.resolveEmail("zq9001")).isEqualTo("zqexact.binh@midomax.vn");
        assertThat(emailService.resolveEmail("zqexact.binh")).isEqualTo("zqexact.binh@midomax.vn");
        assertThat(emailService.resolveEmail("ZQ9002")).isEqualTo("zqexact.cuc@gmail.com");
        // Chỉ một phần họ tên thì không đoán
        assertThat(emailService.resolveEmail("Phạm Thị An")).isNull();
        assertThat(emailService.resolveEmail("Zq Đỗ Văn Bình Minh")).isNull();
    }

    @Test
    void trungHoTenKhacEmailThiKhongGui() {
        user("zqexact.dung1@midomax.vn", "Zq Lê Văn Dũng");
        user("zqexact.dung2@midomax.vn", "Zq Lê Văn Dũng");
        user("zqexact.giang1@midomax.vn", "Zq Lê Thị Giang");
        employee("ZQ9003", "Zq Lê Thị Giang", "zqexact.giang2@midomax.vn", null);
        user("zqexact.ha@midomax.vn", "Zq Lê Thị Hà");
        employee("ZQ9004", "Zq Lê Thị Hà", "ZQEXACT.HA@midomax.vn", "ha@gmail.com"); // cùng một người

        assertThat(emailService.resolveEmail("Zq Lê Văn Dũng")).isNull();
        assertThat(emailService.resolveEmail("Zq Lê Thị Giang")).isNull();
        assertThat(emailService.resolveEmail("Zq Lê Thị Hà")).isEqualTo("zqexact.ha@midomax.vn");
    }

    /** Không tra ra email: không mail, nhưng chuông theo danh tính đó và chuông cho Admin vẫn lưu, không lỗi. */
    @Test
    void khongRaEmailVanLuuChuong() {
        appUserRepository.save(new AppUser("zqexact.admin@midomax.vn", "Zq Quản Lý", "ADMIN"));
        Ticket t = new Ticket();
        t.setId(9292L);
        t.setTitle("Máy chiếu không lên hình");
        t.setReporterName("Nguyễn Văn Tính");
        for (String event : List.of("CREATED", "RESOLVED", "REOPENED")) emailService.sendTicketNotification(t, event);

        mailDispatcher.awaitTicketMails();
        verify(graphEmailService, never()).sendEmail(any(), any(), any());
        assertThat(types("Nguyễn Văn Tính")).containsExactlyInAnyOrder("TICKET_CREATED", "TICKET_RESOLVED");
        assertThat(types("zqexact.admin@midomax.vn")).containsExactlyInAnyOrder("TICKET_CREATED", "TICKET_REOPENED");
    }

    /** Tài khoản nội bộ lưu tên đăng nhập, không phải địa chỉ mail: không gửi vào đó và không che mất mail công ty. */
    @Test
    void taiKhoanNoiBoKhongCoEmail() {
        user("zqlinh", "Zq Nguyễn Thị Linh");
        assertThat(emailService.resolveEmail("zqlinh")).isNull();
        employee("ZQ9005", "Zq Nguyễn Thị Linh", "zqlinh.nt@midomax.vn", null);
        assertThat(emailService.resolveEmail("Zq Nguyễn Thị Linh")).isEqualTo("zqlinh.nt@midomax.vn");
    }

    /** Giao cho tài khoản nội bộ phải lưu đúng tài khoản đó, dù có người tạo trước mang tên chứa/nằm trong chữ đó. */
    @Test
    void nguoiXuLyKhongDoanTheoMotPhanTen() {
        user("zqexact.hoanglong@midomax.vn", "Hoàng Zqlong");
        user("zqlong", "Zq Kỹ thuật");
        user("zqexact.dung1@midomax.vn", "Zq Lê Văn Dũng");
        user("zqexact.dung2@midomax.vn", "Zq Lê Văn Dũng");
        assertThat(ticketService.normalizeAssignee("zqlong")).isEqualTo("zqlong");
        assertThat(ticketService.normalizeAssignee("hoang zqlong")).isEqualTo("zqexact.hoanglong@midomax.vn");
        assertThat(ticketService.normalizeAssignee("Zqexact.HoangLong")).isEqualTo("zqexact.hoanglong@midomax.vn");
        assertThat(ticketService.normalizeAssignee("Zq Lê Văn Dũng")).isEqualTo("Zq Lê Văn Dũng");
        assertThat(ticketService.normalizeAssignee("  ")).isNull();
    }

    /** Người gửi "admin" (biệt danh ra it01) không được làm it01 mất chuông ticket mới. */
    @Test
    void chiBoChuongChinhNguoiGuiKhongBoTheoBietDanh() {
        if (appUserRepository.findAll().stream().noneMatch(u -> "it01@midomax.vn".equalsIgnoreCase(u.getEmail()))) {
            appUserRepository.save(new AppUser("it01@midomax.vn", "Zq IT01", "ROLE_ADMIN"));
        }
        Ticket t = new Ticket();
        t.setId(9292L);
        t.setTitle("Hỏng chuột");
        t.setReporterName("admin");
        emailService.sendTicketNotification(t, "CREATED");
        assertThat(types("it01@midomax.vn")).containsExactly("TICKET_CREATED");
        assertThat(types("admin")).containsExactly("TICKET_CREATED"); // chỉ chuông "đã tiếp nhận", không lặp
    }

    private List<String> types(String recipient) {
        return notificationRepository.findTop20ByRecipientInOrderByCreatedAtDesc(List.of(recipient)).stream()
                .filter(n -> n.getTitle().contains("#9292")).map(Notification::getType).toList();
    }
}

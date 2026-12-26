package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Ticket mới phải báo chuông cho Admin/Manager và IT đúng nhóm danh mục, không chỉ "admin"/"it01".
 * Vai trò phải ghi đúng dạng lưu thật trong DB (ROLE_*), nếu không test xanh mà chuông không tới ai.
 */
@SpringBootTest
@Transactional
class TicketStaffBellRecipientsTest {

    private static final String ADMIN = "zqbell.admin@midomax.vn";
    private static final String IT_SW = "zqbell.itsw@midomax.vn";
    private static final String IT_HD = "zqbell.ithd@midomax.vn";
    private static final String REPORTER = "zqbell.user@midomax.vn";

    @Autowired private EmailService emailService;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private NotificationRepository notificationRepository;
    @MockitoBean private GraphEmailService graphEmailService;

    private void user(String email, String role, ItGroup... groups) {
        AppUser u = new AppUser(email, "Thử " + email, role);
        u.setItGroups(groups.length == 0 ? EnumSet.noneOf(ItGroup.class) : EnumSet.of(groups[0], groups));
        appUserRepository.save(u);
    }

    private long bells(String recipient) {
        return notificationRepository.findTop20ByRecipientInOrderByCreatedAtDesc(List.of(recipient)).stream()
                .filter(n -> n.getTitle() != null && n.getTitle().contains("#9191")).count();
    }

    @Test
    void ticketMoiBaoChuongAdminVaITDungNhom() {
        user(ADMIN, "ROLE_ADMIN");
        user(IT_SW, "ROLE_IT", ItGroup.SOFTWARE);
        user(IT_HD, "ROLE_IT", ItGroup.HELPDESK);
        user(REPORTER, "ROLE_USER");

        Ticket t = new Ticket();
        t.setId(9191L);
        t.setTitle("Lỗi phần mềm kế toán");
        t.setCategory("SOFTWARE");
        t.setReporterName(REPORTER);
        emailService.sendTicketNotification(t, "CREATED");

        assertThat(bells(ADMIN)).isEqualTo(1);
        assertThat(bells(IT_SW)).isEqualTo(1);
        assertThat(bells(IT_HD)).isZero();
        assertThat(bells(REPORTER)).isEqualTo(1); // chuông "đã tiếp nhận" của chính người gửi
    }
}

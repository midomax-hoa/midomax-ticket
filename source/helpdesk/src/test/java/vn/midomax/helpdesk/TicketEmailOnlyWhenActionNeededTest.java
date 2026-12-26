package vn.midomax.helpdesk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Ticket chỉ gửi mail ở bước người nhận cần làm gì đó (IT được giao việc, người gửi cần
 * xác nhận, IT nhận phản hồi còn lỗi). Các bước còn lại chỉ báo chuông. Mọi mail của
 * một ticket dùng chung tiêu đề để Outlook gom vào một cuộc hội thoại.
 */
@SpringBootTest
@Transactional
class TicketEmailOnlyWhenActionNeededTest {

    private static final String REPORTER = "zqmail.nguoigui@midomax.vn";
    private static final String IT = "zqmail.it@midomax.vn";
    private static final String SUBJECT = "[MIDOMAX IT] Ticket #4242: Máy in không in được";

    @Autowired private EmailService emailService;
    @Autowired private MailDispatcher mailDispatcher;
    @MockitoBean private GraphEmailService graphEmailService;

    private Ticket ticket;

    @BeforeEach
    void setUp() {
        ticket = new Ticket();
        ticket.setId(4242L);
        ticket.setTitle("Máy in không in được");
        ticket.setReporterName(REPORTER);
        ticket.setAssignee(IT);
    }

    private void send(String event) {
        mailDispatcher.awaitTicketMails();
        clearInvocations(graphEmailService);
        emailService.sendTicketNotification(ticket, event);
        mailDispatcher.awaitTicketMails(); // mail gửi ở nền: chờ xong rồi mới kiểm
    }

    @Test
    void taoTicketChiMailChoITDuocGiaoKhongMailNguoiGui() {
        send("CREATED");
        verify(graphEmailService).sendEmail(eq(IT), eq(SUBJECT), anyString());
        verify(graphEmailService, never()).sendEmail(eq(REPORTER), anyString(), anyString());
    }

    @Test
    void giaoViecChiMailChoIT() {
        send("ASSIGNED");
        verify(graphEmailService).sendEmail(eq(IT), eq(SUBJECT), anyString());
        verify(graphEmailService, never()).sendEmail(eq(REPORTER), anyString(), anyString());
    }

    @Test
    void xuLyXongMailNguoiGuiDeXacNhan() {
        send("RESOLVED");
        verify(graphEmailService).sendEmail(eq(REPORTER), eq(SUBJECT), anyString());
        verify(graphEmailService, never()).sendEmail(eq(IT), anyString(), anyString());
    }

    @Test
    void dongTicketKhongGuiMailNao() {
        send("CLOSED");
        verify(graphEmailService, never()).sendEmail(anyString(), anyString(), anyString());
    }

    @Test
    void baoConLoiMailChoIT() {
        send("REOPENED");
        verify(graphEmailService, times(1)).sendEmail(eq(IT), eq(SUBJECT), anyString());
    }
}

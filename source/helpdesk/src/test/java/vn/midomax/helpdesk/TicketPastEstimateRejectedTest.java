package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.server.ResponseStatusException;
import vn.midomax.helpdesk.storage.StorageProperties;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Thời gian dự kiến hoàn thành MỚI không được nằm trong quá khứ, và bị từ chối thì không lưu gì cả. */
class TicketPastEstimateRejectedTest extends TicketHttpTestSupport {

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private final DefaultOidcUser admin = login(ADMIN, "ROLE_ADMIN");

    @Autowired private StorageProperties storageProperties;

    private static String at(LocalDateTime time) {
        return time.format(FORMAT);
    }

    private long storedFiles() throws Exception {
        Path dir = Path.of(storageProperties.getLocal().getDir());
        if (!Files.isDirectory(dir)) return 0;
        try (var files = Files.list(dir)) {
            return files.count();
        }
    }

    private void assertRejectedAndNothingSaved(ResultActions result, Ticket before) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(r -> assertThat(r.getResolvedException()).isInstanceOf(ResponseStatusException.class)
                        .hasMessageContaining("quá khứ"));
        Ticket saved = reload(before);
        assertThat(saved.getStatus()).isEqualTo("OPEN");
        assertThat(saved.getTitle()).isEqualTo(before.getTitle());
        assertThat(saved.getPriority()).isEqualTo("LOW");
        assertThat(saved.getAssignee()).isEqualTo(IT_A);
        assertThat(saved.getFixNote()).isNull();
        assertThat(saved.getEstimatedCompletionTime()).isNull();
        assertThat(saved.getCompletedAt()).isNull();
        assertThat(saved.getCompletionImagePath()).isNull();
        assertThat(bells(IT_B, "TICKET_ASSIGNED")).isZero();
        assertThat(bells(REPORTER, "TICKET_RESOLVED")).isZero();
    }

    @Test
    void formChiTietTuChoiVaKhongLuuGiKeCaFile() throws Exception {
        Ticket t = saveTicket("OPEN", IT_A);
        long filesBefore = storedFiles();
        var request = multipart("/ticket/update")
                .file(new MockMultipartFile("completionImageFile", "xong.png", "image/png", new byte[]{1, 2, 3}));
        request.param("id", t.getId().toString()).param("status", "resolved").param("priority", "high")
                .param("assignee", IT_B).param("fixNote", "Không được lưu")
                .param("estimatedCompletionTime", at(LocalDateTime.now().minusHours(1)))
                .with(oidcLogin().oidcUser(admin)).with(csrf());
        assertRejectedAndNothingSaved(mockMvc.perform(request), t);
        assertThat(storedFiles()).isEqualTo(filesBefore);
    }

    @Test
    void suaNhanhTuChoiVaKhongLuuGi() throws Exception {
        Ticket t = saveTicket("OPEN", IT_A);
        assertRejectedAndNothingSaved(postAs(admin, "/ticket/update-inline", t, "status", "resolved",
                "priority", "high", "assignee", IT_B, "fixNote", "Không được lưu",
                "estimatedCompletionTime", at(LocalDateTime.now().minusHours(1))), t);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/ticket/update", "/ticket/update-inline"})
    void lichTuongLaiVaLichCuDaLuuVanLuuBinhThuong(String url) throws Exception {
        LocalDateTime future = LocalDateTime.now().plusDays(1);
        Ticket fresh = saveTicket("OPEN", IT_A);
        postAs(admin, url, fresh, "status", "progress", "estimatedCompletionTime", at(future));
        assertThat(at(reload(fresh).getEstimatedCompletionTime())).isEqualTo(at(future));

        // Lịch đã chốt hôm qua, nay đã qua giờ: gửi lại đúng giá trị đó vẫn lưu được các ô khác
        Ticket old = saveTicket("PROGRESS", IT_A);
        LocalDateTime past = LocalDateTime.now().minusDays(1).withSecond(0).withNano(0);
        old.setEstimatedCompletionTime(past);
        ticketRepository.save(old);
        postAs(admin, url, old, "status", "progress", "fixNote", "Đang chờ linh kiện",
                "estimatedCompletionTime", at(past));
        assertThat(reload(old).getFixNote()).isEqualTo("Đang chờ linh kiện");
        assertThat(reload(old).getEstimatedCompletionTime()).isEqualTo(past);
    }
}

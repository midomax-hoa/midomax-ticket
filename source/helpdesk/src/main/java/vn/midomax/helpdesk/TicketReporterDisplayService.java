package vn.midomax.helpdesk;

import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * Ticket lưu người gửi bằng EMAIL đăng nhập (xem {@link Ticket#getReporterName()}),
 * nên bảng danh sách hiện ra "tinnt@midomax.vn" thay vì "Nguyễn Thành Tín".
 * Service này tra tên hiển thị từ AppUser lúc render, không đụng vào dữ liệu đã lưu
 * để các bộ lọc "ticket của tôi" vẫn so khớp đúng.
 *
 * Nạp bảng user một lần cho cả trang thay vì tra từng ticket, tránh N+1 query.
 */
@Service
public class TicketReporterDisplayService {

    private final AppUserRepository appUserRepository;

    public TicketReporterDisplayService(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    /** Gán tên hiển thị cho cả danh sách ticket bằng một lần đọc bảng user. */
    public void fillDisplayNames(Collection<Ticket> tickets) {
        if (tickets == null || tickets.isEmpty()) {
            return;
        }
        Map<String, String> namesByEmail = loadFullNamesByEmail();
        for (Ticket ticket : tickets) {
            ticket.setReporterDisplayName(lookup(namesByEmail, ticket.getReporterName()));
        }
    }

    /** Dùng cho một ticket lẻ (modal xác nhận tạo ticket, trang chi tiết). */
    public void fillDisplayName(Ticket ticket) {
        if (ticket == null) {
            return;
        }
        ticket.setReporterDisplayName(lookup(loadFullNamesByEmail(), ticket.getReporterName()));
    }

    private Map<String, String> loadFullNamesByEmail() {
        Map<String, String> namesByEmail = new HashMap<>();
        for (AppUser user : appUserRepository.findAll()) {
            String email = user.getEmail();
            String fullName = user.getFullName();
            if (email != null && !email.isBlank() && fullName != null && !fullName.isBlank()) {
                namesByEmail.put(email.trim().toLowerCase(), fullName.trim());
            }
        }
        return namesByEmail;
    }

    /**
     * Không tìm thấy thì trả null để {@link Ticket#getReporterDisplayName()} rơi về
     * giá trị gốc — người gửi ngoài hệ thống vốn đã lưu sẵn tên thật.
     */
    private String lookup(Map<String, String> namesByEmail, String reporterName) {
        if (reporterName == null || reporterName.isBlank()) {
            return null;
        }
        return namesByEmail.get(reporterName.trim().toLowerCase());
    }
}

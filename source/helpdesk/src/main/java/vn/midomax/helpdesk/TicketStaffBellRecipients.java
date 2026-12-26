package vn.midomax.helpdesk;

import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Những người phụ trách cần biết về một ticket chưa có ai nhận (để báo chuông):
 * mọi ADMIN/MANAGER và IT thuộc nhóm chuyên môn trùng danh mục ticket — đúng phạm vi
 * họ được xem ticket ở TicketController. Trước đây chuông chỉ gửi tới tài khoản "admin"
 * và "it01@midomax.vn" nên IT/Admin đăng nhập 365 không bao giờ thấy ticket mới.
 */
@Component
public class TicketStaffBellRecipients {

    private final AppUserRepository appUserRepository;

    public TicketStaffBellRecipients(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    /** Email người nhận, đã bỏ trùng và bỏ những người trong {@code exclude} (không phân biệt hoa thường). */
    public Set<String> forTicket(Ticket ticket, String... exclude) {
        Set<String> skip = new LinkedHashSet<>();
        for (String e : exclude) {
            if (e != null && !e.isBlank()) skip.add(e.trim().toLowerCase());
        }
        ItGroup group = ItGroup.fromString(ticket.getCategory());
        Set<String> result = new LinkedHashSet<>();
        for (AppUser u : appUserRepository.findAll()) {
            String email = u.getEmail();
            if (email == null || email.isBlank()) continue;
            String role = UserAuthorityMapper.normalizeRole(u.getRole()); // DB lưu ROLE_ADMIN, ROLE_IT...
            boolean staff = role.equals("ROLE_ADMIN") || role.equals("ROLE_MANAGER")
                    || (role.equals("ROLE_IT") && group != null && u.getItGroups().contains(group));
            if (staff && !skip.contains(email.trim().toLowerCase())) {
                result.add(email.trim().toLowerCase());
            }
        }
        return result;
    }
}

package vn.midomax.helpdesk;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.stereotype.Controller;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Gợi ý tìm user cho ô tìm ở trang Quản lý User. Nằm dưới /api/admin/** nên SecurityConfig
 * chỉ cho ADMIN gọi — cùng phạm vi với trang /admin/users. Không trả mật khẩu hay dữ liệu nhạy cảm.
 */
@Controller
public class AdminUserSuggestController {

    private final AppUserRepository appUserRepository;

    public AdminUserSuggestController(AppUserRepository appUserRepository) {
        this.appUserRepository = appUserRepository;
    }

    @GetMapping("/api/admin/users/suggest")
    @ResponseBody
    public Map<String, Object> suggest(@RequestParam(required = false) String q) {
        String query = SearchSuggestionResponse.clean(q);
        if (query.isEmpty()) return SearchSuggestionResponse.empty();

        // Khớp chính xác ID / mã chấm công lên đầu, sau đó theo thứ tự id
        List<AppUser> hits = appUserRepository.findAll().stream()
                .filter(u -> SearchSuggestionResponse.matches(query,
                        u.getFullName(), u.getEmail(), u.getEmployeeCode(),
                        u.getId() == null ? null : String.valueOf(u.getId())))
                .sorted(Comparator.comparingInt((AppUser u) -> isExact(u, query) ? 0 : 1))
                .limit(SearchSuggestionResponse.LIMIT + 1L)
                .toList();
        return SearchSuggestionResponse.of(hits, this::toItem);
    }

    private boolean isExact(AppUser u, String query) {
        return (u.getId() != null && String.valueOf(u.getId()).equals(query))
                || (u.getEmployeeCode() != null && u.getEmployeeCode().trim().equalsIgnoreCase(query));
    }

    private SearchSuggestionResponse.Item toItem(AppUser u) {
        String title = u.getFullName() != null && !u.getFullName().isBlank() ? u.getFullName() : u.getEmail();
        Department dept = u.getDepartmentEnum();
        String subtitle = (u.getEmail() == null ? "" : u.getEmail())
                + (dept != null ? " · " + dept.getLabel() : "");
        return new SearchSuggestionResponse.Item(u.getId(), title, subtitle, roleLabel(u.getRole()), null);
    }

    private String roleLabel(String role) {
        if ("ROLE_ADMIN".equals(role)) return "Admin";
        if ("ROLE_IT".equals(role)) return "IT Support";
        return "User";
    }
}

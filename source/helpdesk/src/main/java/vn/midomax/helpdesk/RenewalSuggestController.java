package vn.midomax.helpdesk;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Gợi ý tìm khoản gia hạn cho ô tìm ở trang /renewals. ModuleAccessInterceptor không chặn /renewals
 * nên endpoint gọi lại RenewalAccessGuard.assertCanView — đúng luật xem của trang danh sách
 * (phân hệ Mạng HOẶC Công cụ dụng cụ). Dùng cùng nguồn dữ liệu với trang: findAllForRenewalList.
 */
@Controller
@RequestMapping("/renewals")
public class RenewalSuggestController {

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final SoftwareLicenseRepository repo;
    private final RenewalAccessGuard guard;

    public RenewalSuggestController(SoftwareLicenseRepository repo, RenewalAccessGuard guard) {
        this.repo = repo;
        this.guard = guard;
    }

    /** type (tuỳ chọn) = tab loại đang xem, để gợi ý khớp đúng danh sách đang hiện. */
    @GetMapping("/api/suggest")
    @ResponseBody
    public Map<String, Object> suggest(@RequestParam(required = false) String q,
                                       @RequestParam(required = false) String type,
                                       Authentication authentication) {
        guard.assertCanView(authentication);
        String query = SearchSuggestionResponse.clean(q);
        if (query.isEmpty()) return SearchSuggestionResponse.empty();

        RenewalType activeType = RenewalType.fromCode(type);
        List<SoftwareLicense> rows = activeType == null
                ? repo.findAllForRenewalList()
                : repo.findByTypeForRenewalList(activeType.name());
        return SearchSuggestionResponse.filter(rows,
                r -> SearchSuggestionResponse.matches(query, r.getName(), r.getVendor()),
                this::toItem);
    }

    private SearchSuggestionResponse.Item toItem(SoftwareLicense r) {
        String vendor = r.getVendor() != null && !r.getVendor().isBlank() ? r.getVendor() : "—";
        String due = r.getExpiryDate() != null ? "hạn " + r.getExpiryDate().format(DMY) : "chưa có hạn";
        return new SearchSuggestionResponse.Item(r.getId(), r.getName(), vendor + " · " + due,
                statusLabel(r.getStatus()), "/renewals/" + r.getId() + "/history");
    }

    /** Cùng nhãn với cột "Tình trạng" trong renewals.html. */
    private String statusLabel(String status) {
        if ("EXPIRING".equals(status)) return "Sắp hết hạn";
        if ("EXPIRED".equals(status)) return "Đã quá hạn";
        if ("OVER".equals(status)) return "Cấp vượt số mua";
        if ("INACTIVE".equals(status)) return "Ngừng theo dõi";
        return "Bình thường";
    }
}

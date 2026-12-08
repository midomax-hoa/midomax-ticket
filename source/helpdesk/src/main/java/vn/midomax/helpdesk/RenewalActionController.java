package vn.midomax.helpdesk;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * Ghi nhận gia hạn và xem lịch sử. Tách khỏi {@link RenewalController} (phần CRUD)
 * để mỗi file giữ dưới 200 dòng.
 */
@Controller
@RequestMapping("/renewals")
public class RenewalActionController {

    private static final DateTimeFormatter D_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final SoftwareLicenseRepository repo;
    private final RenewalHistoryRepository historyRepo;
    private final RenewalService renewalService;
    private final RenewalAccessGuard guard;

    public RenewalActionController(SoftwareLicenseRepository repo,
                                   RenewalHistoryRepository historyRepo,
                                   RenewalService renewalService,
                                   RenewalAccessGuard guard) {
        this.repo = repo;
        this.historyRepo = historyRepo;
        this.renewalService = renewalService;
        this.guard = guard;
    }

    /**
     * Ghi nhận đã gia hạn. Người phụ trách bấm được cho khoản của mình dù không phải IT.
     * Lỗi nghiệp vụ trả về dạng thông báo đỏ chứ không để nổ ra trang 500.
     */
    @PostMapping("/renew")
    public String renew(@RequestParam Long licenseId,
                        @RequestParam(required = false) String renewedAt,
                        @RequestParam(required = false) String newExpiry,
                        @RequestParam(required = false) String amount,
                        @RequestParam(required = false) Long fundId,
                        @RequestParam(required = false) Long budgetItemId,
                        @RequestParam(required = false) String invoiceNumber,
                        @RequestParam(value = "invoiceFile", required = false) List<MultipartFile> invoiceFiles,
                        Authentication authentication,
                        RedirectAttributes ra) {
        SoftwareLicense r = repo.findById(licenseId).orElse(null);
        guard.assertCanRenew(authentication, r);
        // Ghi phiếu chi là động vào sổ tài chính — đòi quyền riêng, không chỉ vì là
        // người phụ trách khoản gia hạn.
        if (fundId != null) guard.assertCanWriteExpense(authentication);

        try {
            RenewalForm form = new RenewalForm(licenseId,
                    parseDateOrNull(renewedAt), parseDateOrNull(newExpiry),
                    MoneyParser.parse(amount), fundId, budgetItemId, invoiceNumber, invoiceFiles);
            RenewalService.RenewalResult res = renewalService.renew(r, form,
                    authentication == null ? null : authentication.getName());

            String msg = "Đã gia hạn " + res.name() + " đến " + res.newExpiry().format(D_FMT) + ".";
            msg += res.expenseCreated()
                    ? " Đã ghi phiếu chi vào quỹ " + res.fundName() + "."
                    : " Chưa ghi phiếu chi (không chọn quỹ).";
            if (res.invoiceUploadFailed()) {
                msg += " CHÚ Ý: không lưu được ảnh hóa đơn, cần tải lại bên Quản lý tài chính.";
            }
            ra.addFlashAttribute("successMessage", msg);
        } catch (IllegalArgumentException | DateTimeParseException e) {
            ra.addFlashAttribute("errorMessage", "Không gia hạn được: " + e.getMessage());
        }
        return "redirect:/renewals";
    }

    /** Lịch sử gia hạn của một khoản. */
    @GetMapping("/{id}/history")
    public String history(@PathVariable Long id, Authentication authentication, Model model) {
        guard.assertCanView(authentication);
        SoftwareLicense r = repo.findById(id).orElse(null);
        if (r == null) return "redirect:/renewals";

        List<RenewalHistory> rows = historyRepo.findByLicenseIdOrderByRenewedAtDesc(id);
        model.addAttribute("item", r);
        model.addAttribute("rows", rows);
        model.addAttribute("totalAmount", rows.stream().mapToLong(RenewalHistory::getAmount).sum());
        model.addAttribute("activePage", "renewals");
        return "renewal-history";
    }

    private static LocalDate parseDateOrNull(String raw) {
        return raw == null || raw.isBlank() ? null : LocalDate.parse(raw);
    }
}

package vn.midomax.helpdesk;

import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Trang "Gia hạn & Hợp đồng" (/renewals) — mọi khoản có ngày hết hạn: gói cước mạng,
 * tên miền/hosting, SSL/cloud, license phần mềm, hợp đồng bảo trì.
 *
 * Luật quyền nằm ở {@link RenewalAccessGuard}.
 */
@Controller
@RequestMapping("/renewals")
public class RenewalController {

    private final SoftwareLicenseRepository repo;
    private final RenewalHistoryRepository historyRepo;
    private final RenewalSummaryService summaryService;
    private final RenewalAccessGuard guard;
    private final AppUserRepository userRepository;
    private final ExpenseFundRepository fundRepository;
    private final BudgetItemRepository budgetItemRepository;

    public RenewalController(SoftwareLicenseRepository repo,
                             RenewalHistoryRepository historyRepo,
                             RenewalSummaryService summaryService,
                             RenewalAccessGuard guard,
                             AppUserRepository userRepository,
                             ExpenseFundRepository fundRepository,
                             BudgetItemRepository budgetItemRepository) {
        this.repo = repo;
        this.historyRepo = historyRepo;
        this.summaryService = summaryService;
        this.guard = guard;
        this.userRepository = userRepository;
        this.fundRepository = fundRepository;
        this.budgetItemRepository = budgetItemRepository;
    }

    @GetMapping
    public String list(@RequestParam(required = false) String type,
                       Authentication authentication,
                       Model model) {
        guard.assertCanView(authentication);

        RenewalType activeType = RenewalType.fromCode(type);
        List<SoftwareLicense> rows = activeType == null
                ? repo.findAllForRenewalList()
                : repo.findByTypeForRenewalList(activeType.name());

        model.addAttribute("rows", rows);
        model.addAttribute("summary", summaryService.summarize(rows));
        model.addAttribute("types", RenewalType.values());
        model.addAttribute("cycles", RenewalCycle.values());
        model.addAttribute("activeType", activeType == null ? "" : activeType.name());
        model.addAttribute("users", userRepository.findAll(Sort.by("fullName")));
        model.addAttribute("funds", fundRepository.findAllByOrderByCreatedAtDesc());
        model.addAttribute("budgetItems", budgetItemRepository.findAll());
        // Nút "Đã gia hạn" chỉ hiện ở dòng người này thực sự bấm được — hiện hết rồi
        // để bấm vào ăn 403 là UX tệ. Tính sẵn ở đây vì template không gọi guard được.
        model.addAttribute("renewableIds", rows.stream()
                .filter(r -> guard.canRenew(authentication, r))
                .map(SoftwareLicense::getId)
                .collect(java.util.stream.Collectors.toSet()));
        model.addAttribute("canEdit", guard.canEdit(authentication));
        model.addAttribute("canWriteExpense", guard.canWriteExpense(authentication));
        model.addAttribute("activePage", "renewals");
        return "renewals";
    }

    @PostMapping("/save")
    public String save(@RequestParam(required = false) Long id,
                       @RequestParam String name,
                       @RequestParam(required = false) String vendor,
                       @RequestParam String type,
                       @RequestParam String renewCycle,
                       @RequestParam(required = false) String costAmount,
                       @RequestParam(required = false) String ownerUsername,
                       @RequestParam(required = false) Long budgetItemId,
                       @RequestParam(required = false) Long defaultFundId,
                       @RequestParam(required = false) Integer alertDays,
                       @RequestParam(required = false) Integer purchasedQty,
                       @RequestParam(required = false) Integer assignedQty,
                       @RequestParam(required = false) String expiryDate,
                       @RequestParam(required = false) String note,
                       Authentication authentication,
                       RedirectAttributes ra) {
        guard.assertCanEdit(authentication);

        RenewalType rType = RenewalType.fromCode(type);
        RenewalCycle rCycle = RenewalCycle.fromCode(renewCycle);
        if (name == null || name.isBlank()) {
            return back(ra, "Tên khoản gia hạn không được để trống.", type);
        }
        // Mã lạ thì báo lỗi chứ không âm thầm gán mặc định — gán bừa sẽ cho ra một
        // dòng nằm sai tab mà người tạo không hiểu vì sao.
        if (rType == null) return back(ra, "Loại khoản không hợp lệ.", null);
        if (rCycle == null) return back(ra, "Chu kỳ gia hạn không hợp lệ.", type);

        LocalDate expiry;
        try {
            expiry = expiryDate == null || expiryDate.isBlank() ? null : LocalDate.parse(expiryDate);
        } catch (java.time.format.DateTimeParseException e) {
            return back(ra, "Ngày hết hạn không đúng định dạng.", type);
        }

        SoftwareLicense r;
        if (id == null) {
            r = new SoftwareLicense();
        } else {
            // Không orElseGet(new) — id rác sẽ âm thầm tạo dòng mới trong khi thông báo
            // nói "đã cập nhật", người dùng không biết mình vừa sinh ra bản ghi lạ.
            r = repo.findById(id).orElse(null);
            if (r == null) return back(ra, "Khoản gia hạn không còn tồn tại.", type);
        }

        r.setName(name.trim());
        r.setVendor(blankToNull(vendor));
        r.setType(rType.name());
        r.setRenewCycle(rCycle.name());
        r.setCostAmount(MoneyParser.parse(costAmount));
        r.setOwnerUsername(blankToNull(ownerUsername));
        r.setBudgetItemId(budgetItemId);
        r.setDefaultFundId(defaultFundId);
        // 0 hợp lệ: chỉ nhắc đúng ngày hết hạn. Âm hoặc trống thì về mặc định 30.
        r.setAlertDays(alertDays == null || alertDays < 0 ? 30 : alertDays);
        // Số ghế chỉ có nghĩa với license phần mềm; loại khác giữ 0 cho khỏi hiểu nhầm.
        boolean seats = rType == RenewalType.PHAN_MEM;
        r.setPurchasedQty(seats && purchasedQty != null && purchasedQty > 0 ? purchasedQty : 0);
        r.setAssignedQty(seats && assignedQty != null && assignedQty > 0 ? assignedQty : 0);
        r.setExpiryDate(expiry);
        r.setNote(blankToNull(note));
        if (r.getActive() == null) r.setActive(Boolean.TRUE);
        r.setUpdatedAt(LocalDateTime.now());
        r.setUpdatedBy(authentication == null ? null : authentication.getName());
        repo.save(r);

        ra.addFlashAttribute("successMessage",
                (id == null ? "Đã tạo khoản " : "Đã cập nhật khoản ") + r.getName() + ".");
        return "redirect:/renewals?type=" + rType.name();
    }

    /** Bật/tắt khoản — dùng thay cho xóa khi ngừng dùng, để giữ lịch sử gia hạn. */
    @PostMapping("/toggle-active")
    public String toggleActive(@RequestParam Long id, Authentication authentication, RedirectAttributes ra) {
        guard.assertCanEdit(authentication);
        repo.findById(id).ifPresent(r -> {
            r.setActive(!r.isActiveFlag());
            r.setUpdatedAt(LocalDateTime.now());
            r.setUpdatedBy(authentication == null ? null : authentication.getName());
            repo.save(r);
            ra.addFlashAttribute("successMessage",
                    (r.isActiveFlag() ? "Đã bật lại khoản " : "Đã ngừng theo dõi khoản ") + r.getName() + ".");
        });
        return "redirect:/renewals";
    }

    @PostMapping("/delete")
    public String delete(@RequestParam Long id, Authentication authentication, RedirectAttributes ra) {
        guard.assertCanEdit(authentication);
        SoftwareLicense r = repo.findById(id).orElse(null);
        if (r == null) return "redirect:/renewals";

        // license_id trong renewal_history là khóa mềm: xóa khoản sẽ để lại lịch sử trỏ
        // vào id không còn tồn tại. Đã từng gia hạn thì chỉ cho tắt, không cho xóa.
        if (!historyRepo.findByLicenseIdOrderByRenewedAtDesc(id).isEmpty()) {
            ra.addFlashAttribute("errorMessage", "Khoản \"" + r.getName()
                    + "\" đã có lịch sử gia hạn nên không xóa được. Dùng nút Ngừng theo dõi.");
            return "redirect:/renewals";
        }
        repo.delete(r);
        ra.addFlashAttribute("successMessage", "Đã xóa khoản " + r.getName() + ".");
        return "redirect:/renewals";
    }

    private String back(RedirectAttributes ra, String message, String type) {
        ra.addFlashAttribute("errorMessage", message);
        return "redirect:/renewals" + (type == null || type.isBlank() ? "" : "?type=" + type);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}

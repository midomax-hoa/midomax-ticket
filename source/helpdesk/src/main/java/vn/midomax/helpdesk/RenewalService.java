package vn.midomax.helpdesk;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.midomax.helpdesk.storage.StorageService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Ghi nhận một lần gia hạn: đẩy ngày hết hạn, lưu lịch sử, và nếu có chọn quỹ thì tạo
 * phiếu chi bên module tài chính rồi khấu trừ hạng mục ngân sách.
 *
 * Cả bốn việc nằm trong MỘT transaction — nếu vỡ giữa chừng thì không được để ngày
 * đã đẩy mà tiền chưa ghi, hoặc ngược lại.
 */
@Service
public class RenewalService {

    private final SoftwareLicenseRepository licenseRepo;
    private final RenewalHistoryRepository historyRepo;
    private final ToolExpenseRepository expenseRepo;
    private final ExpenseFundRepository fundRepo;
    private final BudgetItemRepository budgetItemRepo;
    private final BudgetSpentService budgetSpentService;
    private final StorageService storageService;

    public RenewalService(SoftwareLicenseRepository licenseRepo,
                          RenewalHistoryRepository historyRepo,
                          ToolExpenseRepository expenseRepo,
                          ExpenseFundRepository fundRepo,
                          BudgetItemRepository budgetItemRepo,
                          BudgetSpentService budgetSpentService,
                          StorageService storageService) {
        this.licenseRepo = licenseRepo;
        this.historyRepo = historyRepo;
        this.expenseRepo = expenseRepo;
        this.fundRepo = fundRepo;
        this.budgetItemRepo = budgetItemRepo;
        this.budgetSpentService = budgetSpentService;
        this.storageService = storageService;
    }

    /**
     * Kết quả để controller dựng thông báo cho đúng việc đã làm.
     * {@code invoiceUploadFailed} = có gửi ảnh hóa đơn nhưng không lưu được tấm nào;
     * phải nói ra chứ không để người dùng tưởng đã có chứng từ.
     */
    public record RenewalResult(String name, LocalDate newExpiry, boolean expenseCreated,
                                String fundName, boolean invoiceUploadFailed) {
    }

    @Transactional
    public RenewalResult renew(SoftwareLicense r, RenewalForm form, String username) {
        if (r == null) throw new IllegalArgumentException("Không tìm thấy khoản gia hạn.");
        if (!r.isActiveFlag()) {
            throw new IllegalArgumentException("Khoản \"" + r.getName()
                    + "\" đang ngừng theo dõi. Bật lại trước khi ghi nhận gia hạn.");
        }
        if (form.amount() < 0) throw new IllegalArgumentException("Số tiền không được âm.");
        // Chọn quỹ tức là muốn ghi phiếu chi; phiếu chi 0 đồng là vô nghĩa và sẽ làm
        // lệch báo cáo, nên chặn ngay chứ không âm thầm bỏ qua.
        if (form.fundId() != null && form.amount() <= 0) {
            throw new IllegalArgumentException("Đã chọn quỹ thì phải nhập số tiền lớn hơn 0.");
        }

        LocalDate renewedAt = form.renewedAt() != null ? form.renewedAt() : LocalDate.now();
        LocalDate oldExpiry = r.getExpiryDate();
        LocalDate newExpiry = resolveNewExpiry(r, form.newExpiry());
        if (newExpiry == null) {
            throw new IllegalArgumentException("Không xác định được hạn mới — nhập tay ngày hết hạn mới.");
        }

        RenewalHistory h = new RenewalHistory();
        h.setLicenseId(r.getId());
        h.setRenewedAt(renewedAt);
        h.setOldExpiry(oldExpiry);
        h.setNewExpiry(newExpiry);
        h.setAmount(form.amount());
        h.setInvoiceNumber(blankToNull(form.invoiceNumber()));
        h.setCreatedBy(username);
        h.setCreatedAt(LocalDateTime.now());

        String fundName = null;
        boolean expenseCreated = false;
        boolean invoiceUploadFailed = false;
        if (form.fundId() != null) {
            ExpenseFund fund = fundRepo.findById(form.fundId())
                    .orElseThrow(() -> new IllegalArgumentException("Quỹ không tồn tại."));
            if (!fund.isActive()) {
                throw new IllegalArgumentException("Quỹ \"" + fund.getName()
                        + "\" đã khóa, không ghi phiếu chi vào đó được.");
            }
            // Hạng mục thuộc quỹ khác thì phiếu chi sẽ gắn sai chỗ và
            // BudgetSpentService.refresh im lặng không khấu trừ gì — số liệu ngân sách
            // sai mà không ai biết. Chặn ngay tại đây.
            if (form.budgetItemId() != null) {
                BudgetItem item = budgetItemRepo.findById(form.budgetItemId())
                        .orElseThrow(() -> new IllegalArgumentException("Hạng mục ngân sách không tồn tại."));
                if (!form.fundId().equals(item.getFundId())) {
                    throw new IllegalArgumentException("Hạng mục ngân sách không thuộc quỹ đã chọn.");
                }
            }
            ToolExpense e = buildExpense(r, form, renewedAt, username);
            expenseRepo.save(e);
            h.setToolExpenseId(e.getId());
            budgetSpentService.refresh(form.fundId(), form.budgetItemId());
            fundName = fund.getName();
            expenseCreated = true;
            invoiceUploadFailed = hasFiles(form.invoiceFiles()) && e.getInvoicePath() == null;
        }

        historyRepo.save(h);

        r.setExpiryDate(newExpiry);
        // Chu kỳ cảnh báo bắt đầu lại từ đầu, nếu không scheduler vẫn coi là đã nhắc.
        r.setLastAlertDate(null);
        r.setUpdatedAt(LocalDateTime.now());
        r.setUpdatedBy(username);
        licenseRepo.save(r);

        return new RenewalResult(r.getName(), newExpiry, expenseCreated, fundName, invoiceUploadFailed);
    }

    /**
     * Người dùng nhập tay thì tôn trọng. Không nhập thì tính theo chu kỳ:
     * gia hạn sớm cộng từ ngày hết hạn cũ (khỏi mất số ngày đã trả tiền), đã quá hạn
     * thì cộng từ hôm nay vì nhà cung cấp tính lại từ lúc kích hoạt.
     *
     * Lưu ý: cộng dồn theo tháng có trôi ngày — 31/01 ra 28/02, kỳ sau ra 28/03 chứ
     * không về 31. Chấp nhận, vì gói cước tính theo ngày kích hoạt thực tế chứ không
     * theo lịch cứng; muốn đúng ngày thì sửa tay ở modal.
     */
    private LocalDate resolveNewExpiry(SoftwareLicense r, LocalDate fromForm) {
        if (fromForm != null) return fromForm;
        RenewalCycle cycle = r.getCycle();
        if (cycle == null || cycle.getMonths() <= 0) return null;
        LocalDate today = LocalDate.now();
        LocalDate base = r.getExpiryDate() == null || r.getExpiryDate().isBefore(today)
                ? today : r.getExpiryDate();
        return cycle.nextFrom(base);
    }

    private ToolExpense buildExpense(SoftwareLicense r, RenewalForm form,
                                     LocalDate renewedAt, String username) {
        ToolExpense e = new ToolExpense();
        e.setFundId(form.fundId());
        e.setItemName("Gia hạn: " + r.getName());
        e.setAmount(form.amount());
        e.setBudgetItemId(form.budgetItemId());
        e.setCategory("Gia hạn");
        e.setInvoiceNumber(blankToNull(form.invoiceNumber()));
        e.setInvoiceDate(renewedAt);
        e.setNote("Ghi tự động từ trang Gia hạn & Hợp đồng (" + r.getTypeLabel() + ")");
        e.setCreatedBy(username != null ? username : "unknown");
        e.setCreatedAt(LocalDateTime.now());

        String paths = storeInvoiceFiles(form.invoiceFiles());
        if (paths != null) e.setInvoicePath(paths);
        return e;
    }

    /** Nhiều ảnh nối bằng dấu phẩy — cùng quy ước với module chi phí. */
    private String storeInvoiceFiles(List<MultipartFile> files) {
        if (!hasFiles(files)) return null;
        List<String> paths = new ArrayList<>();
        for (MultipartFile f : files) {
            // store() trả null khi lưu thất bại (không ném lỗi) — bỏ qua tấm đó,
            // người gọi so với hasFiles() để biết mà cảnh báo là mất chứng từ.
            String p = storageService.store(f);
            if (p != null) paths.add(p);
        }
        return paths.isEmpty() ? null : String.join(",", paths);
    }

    /** Có ít nhất một file thật sự được chọn (input rỗng vẫn gửi lên một phần tử trống). */
    private static boolean hasFiles(List<MultipartFile> files) {
        return files != null && files.stream().anyMatch(f -> f != null && !f.isEmpty());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}

package vn.midomax.helpdesk;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Nghiệp vụ thêm / sửa / xóa Hạng mục ngân sách ({@link BudgetItem}).
 *
 * Tách khỏi ExpenseController vì mỗi thao tác đều kéo theo tính lại tổng ngân sách
 * của quỹ và gỡ liên kết bên Sổ Hóa Đơn — phần logic này dùng chung ở nhiều chỗ.
 */
@Service
public class BudgetItemService {

    private final BudgetItemRepository budgetItemRepository;
    private final ExpenseFundRepository fundRepository;
    private final InvoiceEntryRepository invoiceRepository;
    private final ToolExpenseRepository expenseRepository;

    public BudgetItemService(BudgetItemRepository budgetItemRepository,
                             ExpenseFundRepository fundRepository,
                             InvoiceEntryRepository invoiceRepository,
                             ToolExpenseRepository expenseRepository) {
        this.budgetItemRepository = budgetItemRepository;
        this.fundRepository = fundRepository;
        this.invoiceRepository = invoiceRepository;
        this.expenseRepository = expenseRepository;
    }

    /** Dữ liệu một hạng mục lấy từ form nhập tay. */
    public record Form(String groupCategory, String subCategory, String itemName,
                       String description, String unit, String costType, String notes,
                       long unitPrice, int quantity, long allocatedAmount) {
    }

    @Transactional
    public BudgetItem create(Long fundId, Form form) {
        BudgetItem item = new BudgetItem();
        item.setFundId(fundId);
        apply(item, form);
        budgetItemRepository.save(item);
        recalcFundTotal(fundId);
        return item;
    }

    /** Sửa hạng mục. Trả về null nếu không tìm thấy. */
    @Transactional
    public BudgetItem update(Long id, Form form) {
        BudgetItem item = budgetItemRepository.findById(id).orElse(null);
        if (item == null) return null;
        apply(item, form);
        budgetItemRepository.save(item);
        recalcFundTotal(item.getFundId());
        return item;
    }

    /**
     * Xóa hạng mục. Hóa đơn / khoản chi đang trỏ tới hạng mục này chỉ bị GỠ LIÊN KẾT
     * (budgetItemId = null), không xóa theo — tiền đã chi thật vẫn phải còn trong sổ,
     * nếu xóa theo thì số liệu quyết toán bị hụt mà không ai biết.
     */
    @Transactional
    public BudgetItem delete(Long id) {
        BudgetItem item = budgetItemRepository.findById(id).orElse(null);
        if (item == null) return null;

        for (InvoiceEntry inv : invoiceRepository.findByBudgetItemIdIn(List.of(id))) {
            inv.setBudgetItemId(null);
            invoiceRepository.save(inv);
        }
        for (ToolExpense e : expenseRepository.findByBudgetItemId(id)) {
            e.setBudgetItemId(null);
            expenseRepository.save(e);
        }

        budgetItemRepository.delete(item);
        recalcFundTotal(item.getFundId());
        return item;
    }

    /**
     * Tổng ngân sách của quỹ = tổng ngân sách cấp của các hạng mục con.
     *
     * Xóa hết hạng mục (tổng = 0) thì GIỮ NGUYÊN số tiền cấp của quỹ thay vì ghi 0:
     * quỹ có thể được cấp tay từ đầu, ghi 0 sẽ làm cột "Còn lại" âm như đang lỗi.
     * Cùng quy ước với lúc import Excel ngân sách.
     */
    @Transactional
    public void recalcFundTotal(Long fundId) {
        if (fundId == null) return;
        long total = budgetItemRepository.sumAllocatedAmountByFundId(fundId);
        if (total <= 0) return;
        fundRepository.findById(fundId).ifPresent(f -> {
            f.setAllocatedAmount(total);
            fundRepository.save(f);
        });
    }

    /**
     * Đổ dữ liệu form vào entity.
     *
     * Thành tiền bỏ trống thì tính = đơn giá × số lượng. Riêng hạng mục ĐÃ LẬP kế hoạch
     * 12 tháng thì ngân sách cấp luôn lấy theo tổng các tháng (giữ đúng quy ước của
     * màn "Ngân sách theo tháng"), không cho form ghi đè gây lệch hai nơi.
     */
    private void apply(BudgetItem item, Form form) {
        item.setGroupCategory(orDefault(form.groupCategory(), "Khác"));
        item.setSubCategory(orDefault(form.subCategory(), "Khác"));
        item.setItemName(form.itemName() == null ? "" : form.itemName().trim());
        item.setDescription(form.description());
        item.setUnit(form.unit());
        item.setCostType(form.costType());
        item.setNotes(form.notes());
        item.setUnitPrice(form.unitPrice());

        int quantity = form.quantity() > 0 ? form.quantity() : 1;
        item.setQuantity(quantity);

        long planTotal = 0;
        for (long m : item.getMonthlyAmountsArray()) planTotal += m;

        if (planTotal > 0) {
            item.setAllocatedAmount(planTotal);
        } else if (form.allocatedAmount() > 0) {
            item.setAllocatedAmount(form.allocatedAmount());
        } else {
            item.setAllocatedAmount(form.unitPrice() * quantity);
        }
    }

    private String orDefault(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }
}

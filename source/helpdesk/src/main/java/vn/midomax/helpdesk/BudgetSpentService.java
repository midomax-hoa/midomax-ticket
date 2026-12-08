package vn.midomax.helpdesk;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * Tính lại số tiền đã chi của một hạng mục ngân sách.
 *
 * Trước đây nằm private trong ExpenseController; tách ra vì luồng gia hạn
 * (RenewalService) cũng ghi phiếu chi và phải khấu trừ ngân sách y hệt — hai chỗ
 * cùng công thức thì phải dùng chung một hàm.
 */
@Service
public class BudgetSpentService {

    private final BudgetItemRepository budgetItemRepository;
    private final ToolExpenseRepository expenseRepository;

    public BudgetSpentService(BudgetItemRepository budgetItemRepository,
                              ToolExpenseRepository expenseRepository) {
        this.budgetItemRepository = budgetItemRepository;
        this.expenseRepository = expenseRepository;
    }

    /**
     * Cộng lại tổng chi của hạng mục từ đầu thay vì cộng dồn — gọi lặp cũng không sai,
     * và tự khớp lại sau khi có khoản chi bị sửa hoặc xóa.
     *
     * <p>Lưu ý phạm vi: chỉ cộng các khoản chi (tool_expense), KHÔNG gồm hóa đơn đối
     * chiếu. Trang chi tiết quỹ tính lại trong bộ nhớ theo công thức đầy đủ
     * (chi + hóa đơn trong kỳ) trước khi hiển thị, nên số lưu ở cột spent_amount chỉ
     * là giá trị tạm. Đừng đọc thẳng cột đó mà không tính lại.
     */
    @Transactional
    public void refresh(Long fundId, Long budgetItemId) {
        if (fundId == null || budgetItemId == null) return;
        budgetItemRepository.findById(budgetItemId)
                // budgetItemId đến từ tham số request; không kiểm tra thì POST một id
                // thuộc quỹ khác sẽ ghi đè spentAmount của quỹ đó thành 0.
                .filter(item -> Objects.equals(item.getFundId(), fundId))
                .ifPresent(item -> {
                    long totalSpent = expenseRepository.findByFundIdOrderByCreatedAtDesc(fundId).stream()
                            .filter(e -> item.getId().equals(e.getBudgetItemId()))
                            .mapToLong(ToolExpense::getAmount)
                            .sum();
                    item.setSpentAmount(totalSpent);
                    budgetItemRepository.save(item);
                });
    }
}

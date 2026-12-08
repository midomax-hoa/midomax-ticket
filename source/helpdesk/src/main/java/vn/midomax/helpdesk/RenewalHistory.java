package vn.midomax.helpdesk;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Một lần gia hạn đã thực hiện. Chỉ ghi thêm, không sửa — để tra cứu lần trước gia
 * hạn ngày nào, hết bao nhiêu tiền, ai làm, và phiếu chi tương ứng bên module tài chính.
 */
@Entity
@Table(name = "renewal_history")
public class RenewalHistory {

    private static final DateTimeFormatter D_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Khoản được gia hạn (SoftwareLicense.id). Khóa mềm, không ràng buộc FK cứng. */
    @Column(name = "license_id", nullable = false)
    private Long licenseId;

    @Column(name = "renewed_at", nullable = false)
    private LocalDate renewedAt;

    @Column(name = "old_expiry")
    private LocalDate oldExpiry;

    @Column(name = "new_expiry")
    private LocalDate newExpiry;

    @Column(name = "amount", nullable = false)
    private long amount = 0L;

    @Column(name = "invoice_number", length = 100)
    private String invoiceNumber;

    /** Phiếu chi đã tạo bên module tài chính (ToolExpense.id); null nếu không chọn quỹ. */
    @Column(name = "tool_expense_id")
    private Long toolExpenseId;

    @Column(name = "created_by", length = 150)
    private String createdBy;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    /**
     * renewed_at là NOT NULL; người gọi quên set thì sẽ vỡ lúc flush thành lỗi 500 khó
     * hiểu. Đặt mặc định ở đây để chỉ cần truyền khi muốn ghi lùi ngày.
     */
    @PrePersist
    void applyDefaults() {
        if (renewedAt == null) renewedAt = LocalDate.now();
        if (createdAt == null) createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getLicenseId() { return licenseId; }
    public void setLicenseId(Long licenseId) { this.licenseId = licenseId; }

    public LocalDate getRenewedAt() { return renewedAt; }
    public void setRenewedAt(LocalDate renewedAt) { this.renewedAt = renewedAt; }

    public LocalDate getOldExpiry() { return oldExpiry; }
    public void setOldExpiry(LocalDate oldExpiry) { this.oldExpiry = oldExpiry; }

    public LocalDate getNewExpiry() { return newExpiry; }
    public void setNewExpiry(LocalDate newExpiry) { this.newExpiry = newExpiry; }

    public long getAmount() { return amount; }
    public void setAmount(long amount) { this.amount = amount; }

    public String getInvoiceNumber() { return invoiceNumber; }
    public void setInvoiceNumber(String invoiceNumber) { this.invoiceNumber = invoiceNumber; }

    public Long getToolExpenseId() { return toolExpenseId; }
    public void setToolExpenseId(Long toolExpenseId) { this.toolExpenseId = toolExpenseId; }

    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public String getRenewedAtStr() { return fmt(renewedAt); }

    public String getOldExpiryStr() { return fmt(oldExpiry); }

    public String getNewExpiryStr() { return fmt(newExpiry); }

    private String fmt(LocalDate d) {
        return d == null ? "" : d.format(D_FMT);
    }
}

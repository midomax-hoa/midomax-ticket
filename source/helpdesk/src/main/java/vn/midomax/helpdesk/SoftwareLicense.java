package vn.midomax.helpdesk;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Một khoản phải gia hạn: gói cước mạng, tên miền/hosting, SSL/cloud, license phần
 * mềm ngoài Microsoft 365, hợp đồng bảo trì. Admin/IT tự tạo và cập nhật tay.
 *
 * Bảng vẫn tên software_license vì ban đầu chỉ dùng cho license phần mềm; nay mở
 * rộng cho mọi thứ có ngày hết hạn thay vì đẻ thêm bảng thứ hai cùng công dụng.
 * License 365 nằm riêng ở bảng license_365 vì nó đếm số đã cấp từ Microsoft.
 */
@Entity
@Table(name = "software_license")
public class SoftwareLicense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Tên khoản, ví dụ "Internet FTTH chi nhánh 1", "midomax.vn", "Adobe Creative Cloud". */
    @Column(name = "name", nullable = false, length = 200)
    private String name;

    /** Nhà cung cấp / hãng / nhà mạng. */
    @Column(name = "vendor", length = 200)
    private String vendor;

    /** Loại khoản — tên hằng của {@link RenewalType}. */
    @Column(name = "type", nullable = false, length = 30)
    private String type = RenewalType.PHAN_MEM.name();

    /** Chu kỳ gia hạn — tên hằng của {@link RenewalCycle}. */
    @Column(name = "renew_cycle", nullable = false, length = 20)
    private String renewCycle = RenewalCycle.YEARLY.name();

    /** Chi phí mỗi kỳ (VND). */
    @Column(name = "cost_amount", nullable = false)
    private long costAmount = 0L;

    /** Người phụ trách — username của AppUser. Khóa mềm: username có thể đổi/nghỉ việc. */
    @Column(name = "owner_username", length = 150)
    private String ownerUsername;

    /** Hạng mục ngân sách mặc định để khấu trừ khi gia hạn (BudgetItem.id). */
    @Column(name = "budget_item_id")
    private Long budgetItemId;

    /** Quỹ mặc định để ghi phiếu chi khi gia hạn (ExpenseFund.id). */
    @Column(name = "default_fund_id")
    private Long defaultFundId;

    /** Nhắc trước bao nhiêu ngày. */
    @Column(name = "alert_days", nullable = false)
    private Integer alertDays = 30;

    /** Ngừng dùng thì tắt chứ không xóa, để giữ lịch sử gia hạn. */
    @Column(name = "active", nullable = false)
    private Boolean active = Boolean.TRUE;

    /** Ngày gần nhất đã bắn chuông — chặn nhắc lặp mỗi sáng cho cùng một mốc. */
    @Column(name = "last_alert_date")
    private LocalDate lastAlertDate;

    /** Số lượng đã mua theo hợp đồng. Chỉ có nghĩa với license phần mềm. */
    @Column(name = "purchased_qty")
    private Integer purchasedQty = 0;

    /** Số đã cấp cho nhân viên — nhập tay vì không có nguồn đồng bộ. */
    @Column(name = "assigned_qty")
    private Integer assignedQty = 0;

    /** Ngày hết hạn. Null = vĩnh viễn / mua đứt. */
    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "note", length = 500)
    private String note;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "updated_by", length = 150)
    private String updatedBy;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getVendor() { return vendor; }
    public void setVendor(String vendor) { this.vendor = vendor; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getRenewCycle() { return renewCycle; }
    public void setRenewCycle(String renewCycle) { this.renewCycle = renewCycle; }

    public long getCostAmount() { return costAmount; }
    public void setCostAmount(long costAmount) { this.costAmount = costAmount; }

    public String getOwnerUsername() { return ownerUsername; }
    public void setOwnerUsername(String ownerUsername) { this.ownerUsername = ownerUsername; }

    public Long getBudgetItemId() { return budgetItemId; }
    public void setBudgetItemId(Long budgetItemId) { this.budgetItemId = budgetItemId; }

    public Long getDefaultFundId() { return defaultFundId; }
    public void setDefaultFundId(Long defaultFundId) { this.defaultFundId = defaultFundId; }

    /** 0 là hợp lệ: chỉ nhắc đúng ngày hết hạn. Chỉ số âm mới rơi về mặc định. */
    public int getAlertDays() { return alertDays == null || alertDays < 0 ? 30 : alertDays; }
    public void setAlertDays(Integer alertDays) { this.alertDays = alertDays; }

    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }

    public LocalDate getLastAlertDate() { return lastAlertDate; }
    public void setLastAlertDate(LocalDate lastAlertDate) { this.lastAlertDate = lastAlertDate; }

    public Integer getPurchasedQty() { return purchasedQty == null ? 0 : purchasedQty; }
    public void setPurchasedQty(Integer purchasedQty) { this.purchasedQty = purchasedQty; }

    public Integer getAssignedQty() { return assignedQty == null ? 0 : assignedQty; }
    public void setAssignedQty(Integer assignedQty) { this.assignedQty = assignedQty; }

    public LocalDate getExpiryDate() { return expiryDate; }
    public void setExpiryDate(LocalDate expiryDate) { this.expiryDate = expiryDate; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }

    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }

    /** Tiện cho code gọi khỏi lo null; getActive() giữ nguyên cho form binding. */
    public boolean isActiveFlag() { return active == null || active; }

    public int getRemaining() { return getPurchasedQty() - getAssignedQty(); }

    /** Nhãn tiếng Việt cho template. */
    public String getTypeLabel() { return RenewalType.labelOf(type); }

    public String getCycleLabel() { return RenewalCycle.labelOf(renewCycle); }

    /** Chu kỳ dạng enum; null nếu dữ liệu hỏng. */
    public RenewalCycle getCycle() { return RenewalCycle.fromCode(renewCycle); }

    /** EXPIRED / EXPIRING / OVER / INACTIVE / OK — để tô màu và lọc. */
    public String getStatus() {
        return RenewalStatusCalculator.statusOf(this, LocalDate.now());
    }

    /** Số ngày còn lại; âm = quá hạn; null = không thời hạn. */
    public Long getDaysLeft() {
        return RenewalStatusCalculator.daysLeft(expiryDate, LocalDate.now());
    }

    public String getDaysLeftText() {
        return RenewalStatusCalculator.daysLeftText(expiryDate, LocalDate.now());
    }

    /**
     * Chi phí quy về mỗi tháng, dùng cho ô thống kê. ONE_TIME không tính vào chi định kỳ.
     * Làm tròn thay vì chia lấy nguyên: 12.500.000/năm chia nguyên ra 1.041.666 đ/tháng,
     * nhân 12 lại thiếu 8 đ so với số gốc và người xem sẽ thắc mắc vì hai ô không khớp.
     */
    public long getMonthlyCost() {
        RenewalCycle c = getCycle();
        if (c == null || c.getMonths() <= 0) return 0L;
        return Math.round(costAmount / (double) c.getMonths());
    }
}

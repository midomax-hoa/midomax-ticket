package vn.midomax.helpdesk;

import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Các con số cho 4 ô thống kê đầu trang /renewals. Tách khỏi controller để
 * controller chỉ còn việc nhận request và trả view.
 */
@Service
public class RenewalSummaryService {

    /**
     * Chỉ tính trên khoản đang dùng (active). Khoản đã tắt vẫn hiện trong bảng cho
     * tra cứu nhưng không được cộng vào chi phí hay đếm cảnh báo — nếu cộng thì
     * con số "chi mỗi tháng" sẽ phình theo mọi hợp đồng đã hủy trong quá khứ.
     */
    public RenewalSummary summarize(List<SoftwareLicense> rows) {
        int expired = 0, expiring = 0, unassigned = 0;
        long monthly = 0L;

        if (rows != null) {
            for (SoftwareLicense r : rows) {
                if (!r.isActiveFlag()) continue;

                String status = r.getStatus();
                if ("EXPIRED".equals(status)) expired++;
                else if ("EXPIRING".equals(status)) expiring++;

                if (r.getOwnerUsername() == null || r.getOwnerUsername().isBlank()) unassigned++;

                monthly += r.getMonthlyCost();
            }
        }
        return new RenewalSummary(expired, expiring, unassigned, monthly, monthly * 12);
    }

    /** Số liệu tổng hợp cho template. */
    public record RenewalSummary(
            int expiredCount,
            int expiringCount,
            /** Khoản chưa gán người phụ trách — không ai nhận chuông nhắc hạn. */
            int unassignedCount,
            long monthlyCost,
            long yearlyCost) {
    }
}

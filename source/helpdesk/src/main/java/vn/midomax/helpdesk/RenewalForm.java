package vn.midomax.helpdesk;

import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

/**
 * Dữ liệu người dùng nhập ở modal "Đã gia hạn". Gom lại thành một object để
 * {@link RenewalService#renew} không phải nhận chục tham số rời.
 */
public record RenewalForm(
        Long licenseId,
        /** Ngày thực hiện gia hạn; null = hôm nay. */
        LocalDate renewedAt,
        /** Hạn mới. Modal tính sẵn theo chu kỳ nhưng người dùng sửa được. */
        LocalDate newExpiry,
        long amount,
        /** Quỹ ghi phiếu chi; null = không ghi, chỉ lưu lịch sử. */
        Long fundId,
        Long budgetItemId,
        String invoiceNumber,
        List<MultipartFile> invoiceFiles) {
}

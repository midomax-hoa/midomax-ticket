package vn.midomax.helpdesk;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Trang "License Khác" cũ. Nội dung đã gộp vào trang Gia hạn &amp; Hợp đồng
 * (/renewals) — cùng một bảng dữ liệu, thêm chu kỳ, chi phí và người phụ trách.
 *
 * Giữ lại route này để link cũ (bookmark, link trong mail đã gửi đi) không chết.
 * Việc tạo/sửa/xóa đã chuyển hết sang RenewalController; không để lại endpoint ghi
 * ở đây vì hai chỗ cùng ghi một bảng là mầm lỗi.
 */
@Controller
@RequestMapping("/assets/software-licenses")
public class SoftwareLicenseController {

    @GetMapping
    public String redirectToRenewals() {
        return "redirect:/renewals?type=" + RenewalType.PHAN_MEM.name();
    }
}

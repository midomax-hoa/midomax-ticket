package vn.midomax.helpdesk;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Luật quyền của trang Gia hạn & Hợp đồng.
 *
 * ModuleAccessInterceptor KHÔNG chặn /renewals: trang trộn nội dung của hai phân hệ
 * (gói cước mạng thuộc Mạng, license thuộc Công cụ dụng cụ) mà interceptor chỉ map
 * được một phân hệ cho mỗi tiền tố URL. Nên quyền xem kiểm ở đây — cùng cách làm với
 * /attendance/requests ("controller tự kiểm tra quyền bên trong").
 */
@Component
public class RenewalAccessGuard {

    private final ModuleAccessService moduleAccessService;

    public RenewalAccessGuard(ModuleAccessService moduleAccessService) {
        this.moduleAccessService = moduleAccessService;
    }

    /** Xem được nếu có phân hệ Mạng HOẶC Công cụ dụng cụ. */
    public boolean canView(Authentication auth) {
        return moduleAccessService.canAccess(auth, AppModule.ASSETS)
                || moduleAccessService.canAccess(auth, AppModule.NETWORK);
    }

    /** Sửa: giữ đúng luật cũ của trang license. */
    public boolean canEdit(Authentication auth) {
        if (auth == null) return false;
        return auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")
                        || a.getAuthority().equals("ROLE_IT")
                        || a.getAuthority().equals("ROLE_MANAGER"));
    }

    /**
     * Người phụ trách được bấm "Đã gia hạn" cho khoản của mình dù không có role quản
     * trị — họ là người thực sự đi làm việc đó.
     *
     * <p>Vẫn phải có phân hệ Mạng hoặc Công cụ dụng cụ (xem {@link #assertCanRenew}):
     * cố tình giữ như vậy để không mở trang cho người chưa được cấp quyền gì. Hệ quả
     * cần biết khi gán người phụ trách: chuông nhắc hạn có link tới /renewals, nên phải
     * chọn người đã có một trong hai phân hệ đó, không thì họ nhận chuông mà bấm vào
     * không mở được trang.
     */
    public boolean canRenew(Authentication auth, SoftwareLicense r) {
        if (canEdit(auth)) return true;
        return isOwner(auth, r);
    }

    /**
     * So khớp người đang đăng nhập với owner_username (lưu dạng email).
     *
     * Không so thẳng {@code auth.getName()} được: tài khoản 365 có thể trả về tên hiển
     * thị thay vì email (xem {@link ReporterIdentity}), còn đăng nhập form thì user gõ
     * phần trước @ cũng vào được. Dùng cùng một luật với
     * {@code ModuleAccessService.userOf} và {@code NotificationController}: khớp email
     * đầy đủ HOẶC phần trước dấu @.
     */
    boolean isOwner(Authentication auth, SoftwareLicense r) {
        if (auth == null || r == null) return false;
        String owner = r.getOwnerUsername();
        if (owner == null || owner.isBlank()) return false;

        String ownerClean = owner.trim().toLowerCase();
        String ownerPrefix = ownerClean.split("@")[0];
        for (String candidate : new String[]{auth.getName(), ReporterIdentity.emailOf(auth)}) {
            if (candidate == null || candidate.isBlank()) continue;
            String clean = candidate.trim().toLowerCase();
            if (clean.equals(ownerClean) || clean.split("@")[0].equals(ownerPrefix)) return true;
        }
        return false;
    }

    /**
     * Ghi phiếu chi vào quỹ là động vào sổ tài chính, nên đòi quyền của phân hệ Tài
     * chính (hoặc role quản trị) — KHÔNG chỉ vì là người phụ trách khoản gia hạn.
     * Nếu không chặn, một nhân viên được gán phụ trách một gói Internet có thể POST
     * fundId bất kỳ kèm số tiền tùy ý và tạo phiếu chi thật.
     */
    public boolean canWriteExpense(Authentication auth) {
        return canEdit(auth) || moduleAccessService.canAccess(auth, AppModule.FINANCE);
    }

    public void assertCanView(Authentication auth) {
        if (!canView(auth)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Bạn chưa được cấp phân hệ Mạng hoặc Công cụ dụng cụ.");
        }
    }

    public void assertCanEdit(Authentication auth) {
        assertCanView(auth);
        if (!canEdit(auth)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Chỉ IT/Admin mới sửa được khoản gia hạn. Bạn chỉ có quyền xem.");
        }
    }

    public void assertCanRenew(Authentication auth, SoftwareLicense r) {
        assertCanView(auth);
        if (!canRenew(auth, r)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Chỉ IT/Admin hoặc người phụ trách khoản này mới ghi nhận gia hạn được.");
        }
    }

    public void assertCanWriteExpense(Authentication auth) {
        if (!canWriteExpense(auth)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Bạn không có quyền ghi phiếu chi. Hãy gia hạn mà không chọn quỹ, "
                            + "rồi nhờ kế toán ghi chi phí bên Quản lý tài chính.");
        }
    }
}

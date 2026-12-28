package vn.midomax.helpdesk.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * Mã CSRF in ra HTML được che (XOR) mỗi lần một khác vì trang có nén gzip (chống dò mã kiểu BREACH).
 * Lúc nhận thì chấp nhận cả mã đã che (input ẩn do Thymeleaf in) lẫn giá trị gốc trong cookie (JS đọc),
 * gửi bằng header hay tham số _csrf đều được.
 */
public class MaskedOrCookieCsrfTokenRequestHandler extends CsrfTokenRequestAttributeHandler {

    private final XorCsrfTokenRequestAttributeHandler masked = new XorCsrfTokenRequestAttributeHandler();

    public MaskedOrCookieCsrfTokenRequestHandler() {
        // null = nạp mã ngay đầu request, để cookie kịp ghi trước khi trang dài bắt đầu gửi về trình duyệt
        masked.setCsrfRequestAttributeName(null);
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
        masked.handle(request, response, csrfToken);
    }

    @Override
    public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
        // Đọc tham số _csrf của form upload = nhận cả tệp (tới 80MB) xuống đĩa. Chưa đăng nhập thì không đọc:
        // không trang công khai nào có form upload.
        String type = request.getContentType();
        if (request.getHeader(csrfToken.getHeaderName()) == null && type != null
                && type.toLowerCase(Locale.ROOT).startsWith("multipart/") && !CsrfRejectedHandler.isLoggedIn()) {
            return null;
        }
        String unmasked = masked.resolveCsrfTokenValue(request, csrfToken);
        return unmasked != null ? unmasked : super.resolveCsrfTokenValue(request, csrfToken);
    }
}

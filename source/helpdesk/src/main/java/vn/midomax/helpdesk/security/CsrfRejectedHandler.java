package vn.midomax.helpdesk.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.web.servlet.MultipartProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.stereotype.Component;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

/**
 * Yêu cầu bị chặn vì thiếu/sai mã CSRF: báo cho người dùng biết phải làm gì thay vì trang lỗi trắng.
 * 403 do không đủ quyền (role) thì giữ nguyên cách xử lý mặc định của Spring.
 */
@Component
public class CsrfRejectedHandler implements AccessDeniedHandler {

    static final String RELOAD_MESSAGE = "Phiên làm việc đã thay đổi, vui lòng tải lại trang (F5) rồi thử lại.";
    /** Trên trang báo lỗi thì F5 chỉ gửi lại đúng form cũ, nên phải quay lại trước. */
    static final String PAGE_MESSAGE = "Phiên làm việc đã thay đổi. Hãy bấm \"Quay lại\", tải lại trang đó rồi nhập và gửi lại.";

    private final AccessDeniedHandler defaultHandler = new AccessDeniedHandlerImpl();
    private final ITemplateEngine templateEngine;
    private final ObjectMapper objectMapper;
    private final MultipartProperties multipartProperties;

    public CsrfRejectedHandler(ITemplateEngine templateEngine, ObjectMapper objectMapper,
                               MultipartProperties multipartProperties) {
        this.templateEngine = templateEngine;
        this.objectMapper = objectMapper;
        this.multipartProperties = multipartProperties;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException denied)
            throws IOException, ServletException {
        if (!(denied instanceof CsrfException)) {
            defaultHandler.handle(request, response, denied);
            return;
        }
        // Form gửi file quá dung lượng: Tomcat bỏ cả các ô khác nên không đọc được _csrf. Nguyên nhân thật là file.
        boolean tooLarge = isLoggedIn() && isUploadUnreadable(request);
        String message = tooLarge
                ? "Tệp gửi lên quá lớn hoặc quá nhiều tệp: tối đa " + multipartProperties.getMaxFileSize().toMegabytes() + "MB mỗi tệp và "
                        + multipartProperties.getMaxRequestSize().toMegabytes() + "MB mỗi lần gửi."
                : RELOAD_MESSAGE;
        int status = tooLarge ? HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE : HttpServletResponse.SC_FORBIDDEN;

        boolean ajax = request.getHeader("X-Requested-With") != null; // $.ajax
        if (!ajax && accepts(request, MediaType.TEXT_HTML_VALUE)) {
            if (!isLoggedIn()) {
                response.sendRedirect(request.getContextPath() + "/login?expired");
                return;
            }
            Context context = new Context(Locale.forLanguageTag("vi"), Map.of("message", tooLarge ? message : PAGE_MESSAGE));
            write(response, status, MediaType.TEXT_HTML, templateEngine.process("form-not-saved", context));
        } else if (ajax && !accepts(request, MediaType.APPLICATION_JSON_VALUE)) {
            // Các trang dùng $.ajax hiện thẳng responseText lên thông báo nên trả chữ thuần
            write(response, status, MediaType.TEXT_PLAIN, message);
        } else {
            write(response, status, MediaType.APPLICATION_JSON, objectMapper.writeValueAsString(
                    Map.of("status", "error", "ok", false, "message", message)));
        }
    }

    private static boolean accepts(HttpServletRequest request, String type) {
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return accept != null && accept.contains(type);
    }

    static boolean isLoggedIn() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken);
    }

    /** getParts() ném lại đúng lỗi lúc CsrfFilter đọc tham số (vượt max-file-size / max-request-size). */
    private static boolean isUploadUnreadable(HttpServletRequest request) {
        String type = request.getContentType();
        if (type == null || !type.toLowerCase(Locale.ROOT).startsWith(MediaType.MULTIPART_FORM_DATA_VALUE)) return false;
        try {
            request.getParts();
            return false;
        } catch (IllegalStateException tooLarge) {
            return true;
        } catch (IOException | ServletException unreadable) {
            return false;
        }
    }

    private static void write(HttpServletResponse response, int status, MediaType type, String body) throws IOException {
        response.setStatus(status);
        response.setContentType(type.toString());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(body);
    }
}

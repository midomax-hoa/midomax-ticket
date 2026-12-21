package vn.midomax.helpdesk;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Địa chỉ quay về danh sách tài sản sau khi lưu. Sửa tài sản thì về đúng bộ lọc + trang đang xem
 * (form gửi kèm location.search trong ô returnQuery) thay vì nhảy về danh sách "Tất cả".
 * Chỉ giữ các tham số của trang danh sách, bỏ mọi thứ khác để không thành open redirect / chèn tham số lạ.
 */
final class AssetListReturnUrl {

    private static final Set<String> KEPT = Set.of("categoryId", "status", "keyword", "page");

    private AssetListReturnUrl() {
    }

    /**
     * @param returnQuery  location.search lúc bấm Lưu (có thể null / rỗng)
     * @param fallbackPage trang dùng khi không có returnQuery (vd thêm mới: trang chứa tài sản mới)
     * @param extra        tham số thêm, dạng "statusDoc=5&docType=X" hoặc null
     */
    static String of(String returnQuery, int fallbackPage, String extra) {
        UriComponentsBuilder b = UriComponentsBuilder.fromPath("/assets");
        boolean kept = false;
        if (returnQuery != null && !returnQuery.isBlank()) {
            String q = returnQuery.startsWith("?") ? returnQuery.substring(1) : returnQuery;
            for (String pair : q.split("&")) {
                int eq = pair.indexOf('=');
                if (eq <= 0) continue;
                String key = decode(pair.substring(0, eq));
                String value = decode(pair.substring(eq + 1));
                if (KEPT.contains(key) && !value.isBlank() && value.length() <= 200) {
                    b.queryParam(key, value);
                    kept = true;
                }
            }
        }
        if (!kept) b.queryParam("page", fallbackPage);
        String url = b.encode().build().toUriString();
        return extra == null ? url : url + (url.contains("?") ? "&" : "?") + extra;
    }

    /**
     * Cho các thao tác khác trên trang tài sản (kiểm kê, xoá, bàn giao, biên bản...): quay về đúng
     * trang danh sách đang xem, lấy từ Referer (cùng trang /assets). Không có thì về /assets như cũ.
     */
    static String back() {
        String ref = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a) {
            ref = a.getRequest().getHeader("Referer");
        }
        if (ref == null) return "/assets";
        try {
            java.net.URI u = java.net.URI.create(ref);
            if (!"/assets".equals(u.getPath()) || u.getRawQuery() == null) return "/assets";
            String url = of(u.getRawQuery(), 1, null);
            return url.equals("/assets?page=1") ? "/assets" : url;
        } catch (IllegalArgumentException e) {
            return "/assets";
        }
    }

    private static String decode(String s) {
        try {
            return URLDecoder.decode(s, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return "";
        }
    }
}

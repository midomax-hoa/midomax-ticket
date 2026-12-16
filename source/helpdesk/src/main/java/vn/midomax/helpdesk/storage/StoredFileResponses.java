package vn.midomax.helpdesk.storage;

import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** Đóng gói {@link StoredFile} thành phản hồi HTTP — dùng chung cho mọi chỗ trả file về trình duyệt. */
public final class StoredFileResponses {

    private StoredFileResponses() {
    }

    /**
     * Chỉ những loại này được mở thẳng trên trình duyệt. Content-Type lưu kèm file do người upload gửi lên,
     * nên một file .html / .svg (có script) mở inline trên domain app sẽ chạy JS với quyền người xem (vd admin).
     */
    private static final java.util.Set<String> INLINE_SAFE = java.util.Set.of(
            "image/jpeg", "image/jpg", "image/pjpeg", "image/png", "image/heic", "image/gif", "image/webp", "image/bmp", "application/pdf");

    public static ResponseEntity<Resource> of(StoredFile file, CacheControl cacheControl) {
        MediaType type = mediaType(file.contentType());
        boolean inline = INLINE_SAFE.contains(type.getType() + "/" + type.getSubtype());
        ResponseEntity.BodyBuilder response = ResponseEntity.ok()
                .contentType(inline ? type : MediaType.APPLICATION_OCTET_STREAM)
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(cacheControl);
        if (!inline) {
            response.header("Content-Disposition", "attachment"); // loại khác: tải về, không render
        }
        if (file.size() >= 0) {
            response.contentLength(file.size());
        }
        return response.body(new InputStreamResource(file.content()));
    }

    private static MediaType mediaType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            return MediaType.parseMediaType(contentType);
        } catch (RuntimeException e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}

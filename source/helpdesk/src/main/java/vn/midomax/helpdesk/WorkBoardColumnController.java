package vn.midomax.helpdesk;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/**
 * API quản lý cột của Bảng công việc (thêm / đổi tên / xoá / sắp thứ tự). Bảng dùng chung cả nhóm
 * nên ai vào được trang Báo cáo công việc đều thêm, đổi tên, sắp cột được; xoá cột chỉ người tạo cột
 * hoặc quản lý (thao tác phá huỷ). Kéo thẻ giữa các cột nằm ở WorkReportController (/board/move) vì cần
 * kiểm quyền từng báo cáo.
 */
@RestController
@RequestMapping("/work-reports/board/columns")
public class WorkBoardColumnController {

    private final WorkBoardColumnService service;

    public WorkBoardColumnController(WorkBoardColumnService service) {
        this.service = service;
    }

    @PostMapping
    public Map<String, Object> create(@RequestParam("name") String name,
                                      @RequestParam(value = "status", required = false) String status,
                                      @RequestParam(value = "review", defaultValue = "false") boolean review, // true = ô đánh giá
                                      Authentication auth) {
        return json(service.create(name, status, review, WorkReportController.currentHandle(auth)));
    }

    @PostMapping("/{id}/rename")
    public Map<String, Object> rename(@PathVariable("id") Long id, @RequestParam("name") String name, Authentication auth) {
        return json(service.rename(id, name, WorkReportController.currentHandle(auth), isAdmin(auth)));
    }

    @PostMapping("/{id}/delete")
    public Map<String, Object> delete(@PathVariable("id") Long id, Authentication auth) {
        service.delete(id, WorkReportController.currentHandle(auth), isManager(auth), isAdmin(auth));
        return Map.of("status", "success");
    }

    @PostMapping("/reorder")
    public Map<String, Object> reorder(@RequestParam("ids") String ids) {
        service.reorder(parseIds(ids));
        return Map.of("status", "success");
    }

    /** Trả lỗi nghiệp vụ dạng {message} để giao diện báo đúng lý do (tên trống, cột cuối của trạng thái...). */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> onError(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode())
                .body(Map.of("status", "error", "message", Objects.toString(e.getReason(), "Lỗi xử lý cột.")));
    }

    static List<Long> parseIds(String csv) {
        List<Long> ids = new ArrayList<>();
        if (csv == null) return ids;
        for (String part : csv.split(",")) {
            try {
                if (!part.isBlank()) ids.add(Long.parseLong(part.trim()));
            } catch (NumberFormatException ignored) {
                // bỏ qua id rác do client gửi
            }
        }
        return ids;
    }

    private static boolean isAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private static boolean isManager(Authentication auth) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> Set.of("ROLE_ADMIN", "ROLE_IT", "ROLE_MANAGER")
                .contains(a.getAuthority()));
    }

    private static Map<String, Object> json(WorkBoardColumn c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("status", "success");
        m.put("id", c.getId());
        m.put("name", c.getName());
        m.put("columnStatus", c.getStatus());
        m.put("review", c.isReview());
        m.put("createdBy", c.getCreatedBy());
        return m;
    }
}

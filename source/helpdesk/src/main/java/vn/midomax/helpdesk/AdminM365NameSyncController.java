package vn.midomax.helpdesk;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Nút "Cập nhật tên từ 365" ở Quản lý user. /api/admin/** chỉ ADMIN vào được (SecurityConfig). */
@RestController
public class AdminM365NameSyncController {

    @Autowired
    private M365NameSyncService nameSyncService;

    @PostMapping("/api/admin/users/sync-365-names")
    public ResponseEntity<Map<String, Object>> syncNames() {
        try {
            M365NameSyncService.Result r = nameSyncService.syncNames();
            return ResponseEntity.ok(Map.of(
                    "checked", r.checked(),
                    "changes", r.changes(),
                    "notFound", r.notFound()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of("error", e.getMessage()));
        }
    }
}

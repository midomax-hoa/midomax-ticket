package vn.midomax.helpdesk;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ký online biên bản tài sản.
 *
 * Hai nhóm endpoint với hai vòng quyền khác nhau:
 * <ul>
 *   <li>/assets/sign/** — cho IT trong trang Công Cụ Dụng Cụ, kế thừa quyền
 *       phân hệ ASSETS từ ModuleAccessInterceptor.</li>
 *   <li>/asset-sign/** — cho nhân viên ký trong ticket: chỉ cần đăng nhập,
 *       từng endpoint tự đối chiếu danh tính (signer/manager/admin-IT).</li>
 * </ul>
 */
@Controller
public class AssetSignController {

    @Autowired
    private AssetSignService signService;

    @Autowired
    private AssetSignPdfService pdfService;

    @Autowired
    private AppUserRepository appUserRepository;

    // ===== Phần IT (trang Công Cụ Dụng Cụ + form tạo ticket) =====

    /** Danh sách user (email + tên) để IT chọn người ký / trưởng phòng xác nhận. */
    @GetMapping("/assets/sign/users")
    @ResponseBody
    public List<Map<String, String>> users() {
        List<Map<String, String>> out = new ArrayList<>();
        for (AppUser u : appUserRepository.findAll()) {
            if (u.getEmail() == null || u.getEmail().isBlank()) continue;
            Map<String, String> m = new LinkedHashMap<>();
            m.put("email", u.getEmail());
            m.put("name", u.getFullName() == null ? "" : u.getFullName());
            m.put("department", u.getDepartment() == null ? "" : u.getDepartment());
            out.add(m);
        }
        out.sort((a, b) -> a.get("name").compareToIgnoreCase(b.get("name")));
        return out;
    }

    /** Biên bản chờ ký chưa gắn ticket — cho form tạo ticket chọn đính kèm. */
    @GetMapping("/assets/sign/pending")
    @ResponseBody
    public List<Map<String, Object>> pending() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (AssetSignRequest r : signService.listPendingUnattached()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("typeLabel", r.getTypeLabel());
            m.put("signerName", r.getSignerName());
            m.put("signerIdentity", r.getSignerIdentity());
            m.put("createdAt", r.getCreatedAtStr());
            out.add(m);
        }
        return out;
    }

    // ===== Phần nhân viên ký trong ticket =====

    /** Thông tin yêu cầu ký gắn với ticket + quyền của người đang xem. */
    @GetMapping("/asset-sign/of-ticket/{ticketId}")
    @ResponseBody
    public Map<String, Object> ofTicket(@PathVariable Long ticketId, Authentication auth) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<AssetSignRequest> list = signService.listOfTicket(ticketId);
        if (list.isEmpty()) {
            out.put("exists", false);
            return out;
        }
        AssetSignRequest r = list.get(0);
        String me = ReporterIdentity.of(auth);
        out.put("exists", true);
        out.put("id", r.getId());
        out.put("typeLabel", r.getTypeLabel());
        out.put("status", r.getStatus());
        out.put("statusLabel", r.getStatusLabel());
        out.put("signerName", r.getSignerName());
        out.put("canSign", r.isPending() && isSame(me, r.getSignerIdentity()));
        out.put("canConfirm", r.isSigned() && isSame(me, r.getManagerIdentity()));
        out.put("done", r.isDone());
        return out;
    }

    /** Trang xem biên bản (HTML từ snapshot) — chỉ người liên quan hoặc admin/IT. */
    @GetMapping("/asset-sign/{id}/preview")
    public String preview(@PathVariable Long id, Authentication auth, Model model) {
        AssetSignRequest req = requireViewable(id, auth);
        AssetSignService.Payload payload = signService.payloadOf(req);
        if (payload == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Biên bản thiếu dữ liệu.");
        }
        model.addAllAttributes(pdfService.baseModel(payload));
        // Đã ký rồi thì trang xem cũng hiện chữ ký + vết, giống hệt bản PDF
        model.addAttribute("signatureDataUrl", req.getSignaturePng());
        model.addAttribute("signerName", req.getSignedAt() != null ? req.getSignerName() : null);
        model.addAttribute("signedLine", pdfService.signedLine(req));
        model.addAttribute("managerLine", pdfService.managerLine(req));
        return "asset-handover-doc";
    }

    /** Nhân viên vẽ chữ ký và xác nhận. */
    @PostMapping("/asset-sign/{id}/sign")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> sign(@PathVariable Long id,
                                                    @RequestParam("signature") String signature,
                                                    Authentication auth,
                                                    HttpServletRequest request) {
        AssetSignRequest req = requireExists(id);
        String me = ReporterIdentity.of(auth);
        if (!isSame(me, req.getSignerIdentity())) {
            return error(HttpStatus.FORBIDDEN, "Chỉ " + req.getSignerName() + " mới ký được biên bản này.");
        }
        if (!req.isPending()) {
            return error(HttpStatus.CONFLICT, "Biên bản không còn ở trạng thái chờ ký.");
        }
        String cleaned = cleanSignature(signature);
        if (cleaned == null) {
            return error(HttpStatus.BAD_REQUEST, "Chữ ký trống hoặc không hợp lệ, vui lòng vẽ lại.");
        }

        signService.sign(req, cleaned, clientIp(request));
        rememberSignature(me, cleaned);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("status", req.getStatus());
        out.put("done", req.isDone());
        return ResponseEntity.ok(out);
    }

    /** Trưởng phòng bấm xác nhận (không ký). */
    @PostMapping("/asset-sign/{id}/manager-confirm")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> managerConfirm(@PathVariable Long id, Authentication auth) {
        AssetSignRequest req = requireExists(id);
        String me = ReporterIdentity.of(auth);
        if (!isSame(me, req.getManagerIdentity())) {
            return error(HttpStatus.FORBIDDEN, "Chỉ trưởng phòng được chỉ định mới xác nhận được.");
        }
        if (!req.isSigned()) {
            return error(HttpStatus.CONFLICT, "Biên bản chưa được nhân viên ký hoặc đã hoàn tất.");
        }
        signService.managerConfirm(req);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("done", true);
        return ResponseEntity.ok(out);
    }

    /** PDF biên bản đã ký: mặc định mở inline trong browser, ?download=true mới tải về. */
    @GetMapping("/asset-sign/{id}/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id,
                                      @RequestParam(value = "download", defaultValue = "false") boolean download,
                                      Authentication auth) throws Exception {
        AssetSignRequest req = requireViewable(id, auth);
        if (!req.isDone()) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Biên bản chưa ký xong.");
        }
        AssetSignService.Payload payload = signService.payloadOf(req);
        byte[] pdf = pdfService.renderSignedPdf(req, payload);

        String filename = "BienBan-da-ky-" + req.getId() + ".pdf";
        String disposition = (download ? "attachment" : "inline")
                + "; filename=\"" + filename + "\"; filename*=UTF-8''"
                + URLEncoder.encode(filename, StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header("Content-Disposition", disposition)
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    // ===== Helpers =====

    private AssetSignRequest requireExists(Long id) {
        AssetSignRequest req = signService.get(id);
        if (req == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Không tìm thấy yêu cầu ký.");
        }
        return req;
    }

    /** Người xem hợp lệ: nhân viên ký, trưởng phòng xác nhận, hoặc ADMIN/IT. */
    private AssetSignRequest requireViewable(Long id, Authentication auth) {
        AssetSignRequest req = requireExists(id);
        String me = ReporterIdentity.of(auth);
        boolean privileged = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_IT".equals(a.getAuthority()));
        if (!privileged && !isSame(me, req.getSignerIdentity()) && !isSame(me, req.getManagerIdentity())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Bạn không có quyền xem biên bản này.");
        }
        return req;
    }

    private static boolean isSame(String a, String b) {
        return a != null && b != null && a.trim().equalsIgnoreCase(b.trim());
    }

    /** Cùng chuẩn với chữ ký đơn nghỉ phép: PNG data URL, tối đa ~200KB. */
    private static String cleanSignature(String signature) {
        if (signature == null || !signature.startsWith("data:image/png;base64,")) return null;
        if (signature.length() > 200_000) return null;
        return signature;
    }

    /** Nhớ chữ ký vào tài khoản (như đơn nghỉ phép) để lần sau tự đổ sẵn. */
    private void rememberSignature(String email, String signature) {
        if (email == null || signature == null) return;
        appUserRepository.findByEmail(email).ifPresent(u -> {
            if (!signature.equals(u.getSignaturePng())) {
                u.setSignaturePng(signature);
                appUserRepository.save(u);
            }
        });
    }

    private static String clientIp(HttpServletRequest request) {
        String fwd = request.getHeader("X-Forwarded-For");
        if (fwd != null && !fwd.isBlank()) {
            return fwd.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private static ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", false);
        out.put("message", message);
        return ResponseEntity.status(status).body(out);
    }
}

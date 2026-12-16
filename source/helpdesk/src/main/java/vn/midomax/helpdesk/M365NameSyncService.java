package vn.midomax.helpdesk;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Admin bấm "Cập nhật tên từ 365": lấy danh sách user trên Microsoft 365 và đổi HỌ TÊN của các
 * tài khoản 365 trong app cho khớp. Chỉ đổi tên — phòng ban, vai trò, quyền do Admin tự quản lý
 * trong app nên không đụng tới. Tài khoản local (đăng nhập bằng mật khẩu) bỏ qua.
 */
@Service
public class M365NameSyncService {

    /** Kết quả 1 lần đồng bộ. changes: "Tên cũ → Tên mới (email)". notFound: email không còn trên 365. */
    public record Result(int checked, List<String> changes, List<String> notFound) {
    }

    @Autowired private AzureUserSyncService azureUserSyncService;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private TicketService ticketService;

    /** Không @Transactional: gọi Graph (HTTP) không được giữ kết nối DB; saveAll tự chạy trong transaction riêng. */
    public Result syncNames() {
        List<Map<String, String>> m365Users = azureUserSyncService.fetchUsersFromMicrosoft365();
        if (m365Users.isEmpty()) {
            // Không lấy được danh sách (lỗi token / mạng): dừng hẳn, không coi như mọi người đã bị xoá
            throw new IllegalStateException("Không lấy được danh sách user từ Microsoft 365, vui lòng thử lại.");
        }
        List<AppUser> users = appUserRepository.findAll();
        Result result = applyNames(users, m365Users);
        if (!result.changes().isEmpty()) {
            appUserRepository.saveAll(users);
            ticketService.invalidateItStaffCache(); // tên IT hiển thị ở Ticket lấy từ cache
        }
        return result;
    }

    /**
     * Đổi tên trên danh sách user (không lưu DB) — tách riêng để test không cần gọi Graph.
     * Khớp theo email đầy đủ (mail hoặc UPN) trước; không có thì theo phần trước @ — nhưng chỉ khi
     * phần đó là của DUY NHẤT 1 người trên 365 (nhiều domain trùng prefix thì không đoán, tránh gán tên người khác).
     */
    static Result applyNames(List<AppUser> users, List<Map<String, String>> m365Users) {
        Map<String, String> nameByEmail = new HashMap<>(); // "" = có trên 365 nhưng không có tên → giữ nguyên
        Map<String, String> nameByPrefix = new HashMap<>();
        Map<String, String> ownerOfPrefix = new HashMap<>();
        java.util.Set<String> ambiguous = new java.util.HashSet<>();
        for (Map<String, String> m : m365Users) {
            String name = m.get("fullName") == null ? "" : m.get("fullName").trim();
            String mail = lower(m.get("email"));
            String upn = lower(m.get("upn"));
            String id = mail.isEmpty() ? upn : mail; // định danh 1 người trên 365
            for (String e : new String[]{mail, upn}) {
                if (e.isEmpty()) continue;
                nameByEmail.put(e, name);
                String prefix = e.split("@")[0];
                String owner = ownerOfPrefix.putIfAbsent(prefix, id);
                if (owner != null && !owner.equals(id)) ambiguous.add(prefix);
                nameByPrefix.putIfAbsent(prefix, name);
            }
        }
        ambiguous.forEach(nameByPrefix::remove);

        int checked = 0;
        List<String> changes = new ArrayList<>();
        List<String> notFound = new ArrayList<>();
        for (AppUser u : users) {
            String email = lower(u.getEmail());
            if (u.isLocal() || email.isEmpty()) continue;
            checked++;
            String name = nameByEmail.containsKey(email) ? nameByEmail.get(email) : nameByPrefix.get(email.split("@")[0]);
            if (name == null) {
                // Trùng prefix ở nhiều người thì không phải "không còn trên 365" — chỉ là không đoán được
                if (!ambiguous.contains(email.split("@")[0])) notFound.add(u.getEmail());
            } else if (!name.isEmpty() && !name.equals(u.getFullName())) {
                changes.add((u.getFullName() == null ? "(trống)" : u.getFullName()) + " → " + name + " (" + u.getEmail() + ")");
                u.setFullName(name);
            }
        }
        return new Result(checked, changes, notFound);
    }

    private static String lower(String s) {
        return s == null ? "" : s.trim().toLowerCase();
    }
}

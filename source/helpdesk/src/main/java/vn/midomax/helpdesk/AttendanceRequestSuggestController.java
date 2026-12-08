package vn.midomax.helpdesk;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Objects;

/**
 * Gợi ý tìm đơn nghỉ / bổ sung công / làm online ở trang /attendance/requests.
 * ModuleAccessInterceptor bỏ qua /attendance/requests nên quyền kiểm tại đây, y như
 * AttendanceController: chỉ trưởng phòng hoặc nhân sự (phòng NSHC / Admin) được dùng.
 * Phạm vi: nhân sự thấy mọi đơn; trưởng phòng chỉ thấy đơn của phòng mình.
 */
@Controller
public class AttendanceRequestSuggestController {

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final LeaveRequestRepository leaveRequestRepo;
    private final ModuleAccessService moduleAccessService;

    public AttendanceRequestSuggestController(LeaveRequestRepository leaveRequestRepo,
                                              ModuleAccessService moduleAccessService) {
        this.leaveRequestRepo = leaveRequestRepo;
        this.moduleAccessService = moduleAccessService;
    }

    @GetMapping("/attendance/requests/api/suggest")
    @ResponseBody
    public Map<String, Object> suggest(@RequestParam(required = false) String q, Authentication authentication) {
        AppUser me = currentUser(authentication);
        boolean hr = isHr(me);
        if (me == null || !(hr || me.isDeptHead())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền xem danh sách đơn.");
        }
        String query = SearchSuggestionResponse.clean(q);
        if (query.isEmpty()) return SearchSuggestionResponse.empty();

        // Đơn mới nhất lên đầu; lọc theo phòng rồi mới tới từ khoá
        return SearchSuggestionResponse.filter(
                leaveRequestRepo.findAll(Sort.by(Sort.Direction.DESC, "createdAt")),
                r -> (hr || (me.getDepartment() != null && Objects.equals(me.getDepartment(), r.getDepartment())))
                        && SearchSuggestionResponse.matches(query, r.getRequesterFullName(), r.getRequesterName(),
                        r.getEmployeeCode(), r.getTypeLabel(), r.getDetailLabel(), r.getReason(), r.getStatusLabel()),
                this::toItem);
    }

    private SearchSuggestionResponse.Item toItem(LeaveRequest r) {
        String name = r.getRequesterFullName() != null && !r.getRequesterFullName().isBlank()
                ? r.getRequesterFullName() : r.getRequesterName();
        String dates = r.getRequestDate() == null ? "" : r.getRequestDate().format(DMY);
        if (r.getEffectiveToDate() != null && !r.getEffectiveToDate().equals(r.getRequestDate())) {
            dates += " – " + r.getEffectiveToDate().format(DMY);
        }
        return new SearchSuggestionResponse.Item(r.getId(),
                (name == null ? r.getEmployeeCode() : name) + " — " + r.getTypeLabel(),
                dates + " · " + r.getStatusLabel(),
                null,
                "/attendance/requests/" + r.getId() + "/view");
    }

    /** Trưởng phòng cấp 1 hoặc nhân sự: phòng NSHC hoặc Admin (cùng luật AttendanceController.isHr). */
    private boolean isHr(AppUser u) {
        return u != null && ("ROLE_ADMIN".equals(u.getRole()) || "NSHC".equals(u.getDepartment()));
    }

    private AppUser currentUser(Authentication auth) {
        if (auth == null) return null;
        AppUser u = moduleAccessService.userOf(auth.getName());
        return u != null ? u : moduleAccessService.userOf(ReporterIdentity.emailOf(auth));
    }
}

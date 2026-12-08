package vn.midomax.helpdesk;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Gợi ý tìm cho các ô tìm của phân hệ Nhân sự: Quản lý nhân viên, Lịch chấm công, Bảng công.
 * Cả ba URL đều nằm dưới /employees hoặc /attendance nên ModuleAccessInterceptor tự chặn người
 * chưa có phân hệ HR — cùng phạm vi với các trang gốc. Tên/mã khớp không phân biệt dấu.
 */
@Controller
public class HrSearchSuggestController {

    private final EmployeeService employeeService;
    private final AttendanceService attendanceService;
    private final AppUserRepository appUserRepository;
    private final AttendanceDeviceRepository deviceRepo;

    public HrSearchSuggestController(EmployeeService employeeService,
                                     AttendanceService attendanceService,
                                     AppUserRepository appUserRepository,
                                     AttendanceDeviceRepository deviceRepo) {
        this.employeeService = employeeService;
        this.attendanceService = attendanceService;
        this.appUserRepository = appUserRepository;
        this.deviceRepo = deviceRepo;
    }

    /** Quản lý nhân viên: chọn → mở hồ sơ ở chế độ xem (deep link sẵn có của trang). */
    @GetMapping("/employees/api/suggest")
    @ResponseBody
    public Map<String, Object> suggestEmployees(@RequestParam(required = false) String q) {
        String query = SearchSuggestionResponse.clean(q);
        if (query.isEmpty()) return SearchSuggestionResponse.empty();

        List<Employee> hits = employeeService.getAllEmployees().stream()
                .filter(e -> SearchSuggestionResponse.matches(query, e.getFullName(), e.getEmployeeCode()))
                .sorted(Comparator.comparingInt((Employee e) -> isCode(e.getEmployeeCode(), query) ? 0 : 1))
                .limit(SearchSuggestionResponse.LIMIT + 1L)
                .toList();
        return SearchSuggestionResponse.of(hits, e -> new SearchSuggestionResponse.Item(
                e.getId(),
                e.getFullName() != null && !e.getFullName().isBlank() ? e.getFullName() : e.getEmployeeCode(),
                join(e.getEmployeeCode(), e.getDepartment()),
                e.getWorkStatus(),
                "/employees?id=" + e.getId() + "&action=view"));
    }

    /** Lịch chấm công: chọn → lọc lịch theo mã người đó (giữ tháng, năm, phòng ban đang chọn). */
    @GetMapping("/attendance/api/suggest-people")
    @ResponseBody
    public Map<String, Object> suggestAttendancePeople(@RequestParam(required = false) String q,
                                                       @RequestParam(required = false) Integer month,
                                                       @RequestParam(required = false) Integer year,
                                                       @RequestParam(required = false) String department,
                                                       @RequestParam(required = false) Long deviceId) {
        String query = SearchSuggestionResponse.clean(q);
        if (query.isEmpty()) return SearchSuggestionResponse.empty();
        YearMonth ym = resolveMonth(month, year);

        // Cùng bộ lọc với AttendanceController.calendar: máy, phòng ban, rồi mới tới từ khoá
        List<AttendanceService.Person> hits = attendanceService.roster().stream()
                .filter(p -> deviceId == null || deviceId.equals(p.getDeviceId()))
                .filter(p -> department == null || department.isBlank() || department.equals(p.getDepartment()))
                .filter(p -> SearchSuggestionResponse.matches(query, p.getName(), p.getCode()))
                .sorted(Comparator.comparingInt((AttendanceService.Person p) -> isCode(p.getCode(), query) ? 0 : 1))
                .limit(SearchSuggestionResponse.LIMIT + 1L)
                .toList();
        return SearchSuggestionResponse.of(hits, p -> {
            UriComponentsBuilder url = UriComponentsBuilder.fromPath("/attendance")
                    .queryParam("search", p.getCode())
                    .queryParam("month", ym.getMonthValue())
                    .queryParam("year", ym.getYear());
            // Cùng mã ở hai văn phòng là hai người khác nhau → khoá luôn theo máy của người được chọn
            if (p.getDeviceId() != null) url.queryParam("deviceId", p.getDeviceId());
            if (department != null && !department.isBlank()) url.queryParam("department", department);
            return new SearchSuggestionResponse.Item(p.personKey(),
                    p.getName() != null ? p.getName() : p.getCode(),
                    join("Mã " + p.getCode(), p.getDepartment(), p.getDeviceName()),
                    null,
                    url.build().encode().toUriString());
        });
    }

    /**
     * Bảng công: nguồn là user có mã chấm công (giống TimesheetRow.buildRows). Chọn → xem trước
     * bảng công tháng đang chọn của người đó.
     */
    @GetMapping("/attendance/timesheet/api/suggest")
    @ResponseBody
    public Map<String, Object> suggestTimesheet(@RequestParam(required = false) String q,
                                                @RequestParam(required = false) Integer month,
                                                @RequestParam(required = false) Integer year,
                                                @RequestParam(required = false) String department,
                                                @RequestParam(required = false) Long deviceId) {
        String query = SearchSuggestionResponse.clean(q);
        if (query.isEmpty()) return SearchSuggestionResponse.empty();
        YearMonth ym = resolveMonth(month, year);

        Map<Long, String> deviceNames = new HashMap<>();
        for (AttendanceDevice d : deviceRepo.findAll()) deviceNames.put(d.getId(), d.getName());
        Department deptFilter = Department.fromString(department);

        List<AppUser> hits = appUserRepository.findAll().stream()
                // Mã "0" là quy ước chưa có mã chấm công — bỏ qua như trống (đúng luật của bảng công)
                .filter(u -> u.getEmployeeCode() != null && !u.getEmployeeCode().isBlank()
                        && !u.getEmployeeCode().trim().equals("0"))
                .filter(u -> deviceId == null || deviceId.equals(u.getAttendanceDeviceId()))
                .filter(u -> deptFilter == null || Department.fromString(u.getDepartment()) == deptFilter)
                .filter(u -> SearchSuggestionResponse.matches(query, u.getFullName(), u.getEmail(), u.getEmployeeCode()))
                .sorted(Comparator.comparingInt((AppUser u) -> isCode(u.getEmployeeCode(), query) ? 0 : 1))
                .limit(SearchSuggestionResponse.LIMIT + 1L)
                .toList();
        return SearchSuggestionResponse.of(hits, u -> {
            Department d = Department.fromString(u.getDepartment());
            String code = u.getEmployeeCode().trim();
            String url = UriComponentsBuilder.fromPath("/attendance/timesheet/preview")
                    .queryParam("month", ym.getMonthValue())
                    .queryParam("year", ym.getYear())
                    .queryParam("employeeCode", code)
                    .build().encode().toUriString();
            return new SearchSuggestionResponse.Item(u.getId(),
                    u.getFullName() != null && !u.getFullName().isBlank() ? u.getFullName() : u.getEmail(),
                    join("Mã " + code, d != null ? d.getLabel() : u.getDepartment(),
                            deviceNames.get(u.getAttendanceDeviceId())),
                    null, url);
        });
    }

    private static boolean isCode(String code, String query) {
        return code != null && code.trim().equalsIgnoreCase(query);
    }

    /** Nối các phần không rỗng bằng " · ". */
    private static String join(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null || p.isBlank()) continue;
            if (sb.length() > 0) sb.append(" · ");
            sb.append(p.trim());
        }
        return sb.toString();
    }

    private static YearMonth resolveMonth(Integer month, Integer year) {
        YearMonth now = YearMonth.now();
        int m = month == null ? now.getMonthValue() : Math.min(Math.max(month, 1), 12);
        int y = year == null ? now.getYear() : Math.min(Math.max(year, 2000), 2200);
        return YearMonth.of(y, m);
    }
}

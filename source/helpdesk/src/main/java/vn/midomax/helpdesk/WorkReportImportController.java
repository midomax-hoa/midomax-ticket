package vn.midomax.helpdesk;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.io.InputStream;

/**
 * Nhập công việc / dự án cũ bằng Excel ở Theo dõi công việc: tải file mẫu, rồi tải file đã điền lên.
 * Nằm dưới /work-reports nên cùng luật vào phân hệ (ModuleAccessInterceptor) với trang chính.
 */
@Controller
public class WorkReportImportController {

    private static final long MAX_BYTES = 5L * 1024 * 1024;

    @Autowired private WorkReportImportService importService;
    @Autowired private WorkProjectService projects;

    @GetMapping("/work-reports/import-template")
    public ResponseEntity<byte[]> template() throws IOException {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=Mau_Nhap_Theo_Doi_Cong_Viec.xlsx")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(WorkReportImportTemplate.build());
    }

    @PostMapping("/work-reports/import")
    public String importFile(@RequestParam("file") MultipartFile file, Authentication authentication,
                             RedirectAttributes ra) {
        String name = file == null ? "" : String.valueOf(file.getOriginalFilename()).toLowerCase();
        if (file == null || file.isEmpty() || !name.endsWith(".xlsx")) {
            ra.addFlashAttribute("errorMessage", "Hãy chọn file Excel .xlsx theo đúng file mẫu.");
            return "redirect:/work-reports";
        }
        if (file.getSize() > MAX_BYTES) {
            ra.addFlashAttribute("errorMessage", "File quá 5 MB, hãy chia nhỏ.");
            return "redirect:/work-reports";
        }
        String me = WorkReportController.currentHandle(authentication);
        try (InputStream in = file.getInputStream()) {
            WorkReportImportService.Result res = importService.importFile(in, me);
            if (res.ok()) {
                ra.addFlashAttribute("successMessage", "Đã nhập " + res.parents() + " việc cha và "
                        + res.children() + " việc con từ file." + projects.outsiderNote(res.projectNames(), me));
            } else {
                ra.addFlashAttribute("importErrors", res.errors().stream().limit(50).toList());
                ra.addFlashAttribute("importErrorCount", res.errors().size());
            }
        } catch (IOException | RuntimeException e) {
            // Không đưa thông báo lỗi kỹ thuật (SQL...) ra màn hình; chi tiết nằm trong log
            org.slf4j.LoggerFactory.getLogger(WorkReportImportController.class).warn("Nhập Excel công việc lỗi", e);
            ra.addFlashAttribute("errorMessage", "Không nhập được file, chưa có dòng nào được lưu. Hãy kiểm tra lại nội dung file rồi thử lại.");
        }
        return "redirect:/work-reports";
    }
}

package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm tra sinh PDF biên bản đã ký: render template asset-handover-doc.html
 * bằng openhtmltopdf, không cần Spring context hay DB.
 */
class AssetSignPdfServiceTest {

    private AssetSignPdfService serviceWithStandaloneEngine() throws Exception {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        TemplateEngine engine = new org.thymeleaf.spring6.SpringTemplateEngine();
        engine.setTemplateResolver(resolver);

        AssetSignPdfService service = new AssetSignPdfService();
        Field f = AssetSignPdfService.class.getDeclaredField("templateEngine");
        f.setAccessible(true);
        f.set(service, engine);
        return service;
    }

    @Test
    void renderSignedPdf_tao_duoc_pdf_tieng_viet_co_chu_ky() throws Exception {
        AssetSignPdfService service = serviceWithStandaloneEngine();

        AssetSignService.Payload payload = new AssetSignService.Payload(
                "HANDOVER", "09/09/2026",
                "Nguyễn Văn Giao", "IT Helpdesk", "Bộ phận IT Helpdesk",
                "Trần Thị Nhận", "Nhân viên", "Bộ phận Marketing",
                "MDM-00112",
                List.of(new AssetHandoverService.DocRow("1", "Laptop DELL", "i5/16GB/512GB",
                        "CY75D24 / MDM-00112", "1", "Đang dùng tốt")), "2B Tran Khanh Du");

        AssetSignRequest req = new AssetSignRequest();
        req.setId(1L);
        req.setSignerIdentity("nhanvien@midomax.vn");
        req.setSignerName("Trần Thị Nhận");
        // Chữ ký giả 1x1 px PNG — chỉ cần đúng định dạng data URL
        req.setSignaturePng("data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");
        req.setSignedAt(LocalDateTime.of(2026, 9, 9, 10, 30));
        req.setSignedIp("10.0.0.5");

        byte[] pdf = service.renderSignedPdf(req, payload);

        assertNotNull(pdf);
        assertTrue(pdf.length > 1000, "PDF quá nhỏ, có thể render lỗi");
        assertEquals("%PDF", new String(pdf, 0, 4));

        // Lưu ra target để mở kiểm tra mắt thường khi cần
        Path out = Path.of("target", "test-bien-ban-da-ky.pdf");
        Files.createDirectories(out.getParent());
        Files.write(out, pdf);
    }

    @Test
    void signedLine_du_ten_thoi_diem_ip() {
        AssetSignPdfService service = new AssetSignPdfService();
        AssetSignRequest req = new AssetSignRequest();
        req.setSignerIdentity("nv@midomax.vn");
        req.setSignerName("Trần Thị Nhận");
        req.setSignedAt(LocalDateTime.of(2026, 9, 9, 10, 30));
        req.setSignedIp("10.0.0.5");

        String line = service.signedLine(req);
        assertTrue(line.contains("Trần Thị Nhận"));
        assertTrue(line.contains("09/09/2026 10:30"));
        assertTrue(line.contains("10.0.0.5"));
    }
}

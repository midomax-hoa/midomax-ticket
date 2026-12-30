package vn.midomax.helpdesk;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Map;

/**
 * Sinh PDF biên bản đã ký từ template asset-handover-doc.html (Thymeleaf) bằng
 * openhtmltopdf — Java thuần, không cần LibreOffice/Word trên server.
 *
 * Font Times New Roman nhúng từ resources/fonts để tiếng Việt hiển thị đúng;
 * logo và chữ ký truyền vào dạng data URI vì PDF không tải được URL ngoài.
 */
@Service
public class AssetSignPdfService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Autowired
    private TemplateEngine templateEngine;

    /** Biến chung cho cả trang xem trước lẫn PDF — controller preview cũng gọi hàm này. */
    public Map<String, Object> baseModel(AssetSignService.Payload payload) {
        Map<String, Object> model = new java.util.HashMap<>();
        model.put("payload", payload);
        model.put("companyName", AssetHandoverService.COMPANY_NAME);
        model.put("companyAddress", "Địa chỉ: " + AssetDocAddress.orDefault(payload.address()));
        model.put("commitments", AssetHandoverService.COMMITMENTS);
        model.put("sanctions", AssetHandoverService.SANCTIONS);
        model.put("logoDataUri", logoDataUri());
        return model;
    }

    /** Render PDF biên bản có chữ ký + dòng vết tài khoản. */
    public byte[] renderSignedPdf(AssetSignRequest req, AssetSignService.Payload payload) throws IOException {
        Map<String, Object> model = baseModel(payload);
        model.put("signatureDataUrl", req.getSignaturePng());
        model.put("signerName", req.getSignerName());
        model.put("signedLine", signedLine(req));
        model.put("managerLine", managerLine(req));

        Context ctx = new Context();
        ctx.setVariables(model);
        String html = templateEngine.process("asset-handover-doc", ctx);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            useFont(builder, "fonts/times.ttf", 400, false);
            useFont(builder, "fonts/timesbd.ttf", 700, false);
            useFont(builder, "fonts/timesi.ttf", 400, true);
            builder.withHtmlContent(html, null);
            builder.toStream(out);
            builder.run();
            return out.toByteArray();
        }
    }

    public String signedLine(AssetSignRequest req) {
        if (req.getSignedAt() == null) return null;
        return "Ký điện tử bởi " + nvl(req.getSignerName(), req.getSignerIdentity())
                + " (" + req.getSignerIdentity() + ") lúc " + req.getSignedAt().format(DT_FMT)
                + (req.getSignedIp() != null ? " (IP " + req.getSignedIp() + ")" : "");
    }

    public String managerLine(AssetSignRequest req) {
        if (req.getManagerConfirmedAt() == null) return null;
        return "Xác nhận điện tử bởi " + req.getManagerIdentity()
                + " lúc " + req.getManagerConfirmedAt().format(DT_FMT);
    }

    private void useFont(PdfRendererBuilder builder, String path, int weight, boolean italic) {
        ClassPathResource res = new ClassPathResource(path);
        if (!res.exists()) return; // thiếu font thì PDF vẫn sinh được, chỉ xấu chữ
        builder.useFont(() -> {
            try {
                return res.getInputStream();
            } catch (IOException e) {
                return null;
            }
        }, "Times New Roman", weight,
                italic ? com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle.ITALIC
                       : com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder.FontStyle.NORMAL,
                true);
    }

    /** Logo cùng file với biên bản Word; thiếu file thì biên bản không có logo. */
    private String logoDataUri() {
        ClassPathResource logo = new ClassPathResource("static/images/logo-midomax.png");
        if (!logo.exists()) return null;
        try (InputStream in = logo.getInputStream()) {
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(in.readAllBytes());
        } catch (IOException e) {
            return null;
        }
    }

    private static String nvl(String v, String fallback) {
        return v == null || v.isBlank() ? fallback : v;
    }
}

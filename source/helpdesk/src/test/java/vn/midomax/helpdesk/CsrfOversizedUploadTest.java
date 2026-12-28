package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Form upload vượt dung lượng, chạy trên Tomcat thật (MockMvc không đọc multipart): Tomcat bỏ cả ô _csrf
 * nên bộ lọc CSRF chặn — người dùng phải được báo là file quá lớn chứ không phải "tải lại trang".
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.servlet.multipart.max-file-size=1MB", "spring.servlet.multipart.max-request-size=2MB"})
class CsrfOversizedUploadTest {

    private static final String USERNAME = "zqcsrf.upload";

    @LocalServerPort private int port;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    private final CookieManager cookies = new CookieManager();
    private final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

    @Test
    void fileQuaLonDuocBaoDungNguyenNhan() throws Exception {
        AppUser user = new AppUser(USERNAME, "Zq Upload", "ROLE_ADMIN");
        user.setPassword(passwordEncoder.encode("matkhau-thu"));
        user = appUserRepository.save(user);
        try {
            send(request("/login").GET());
            HttpResponse<String> login = send(request("/login")
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString("username=" + USERNAME + "&password=matkhau-thu&_csrf=" + token())));
            assertThat(login.headers().firstValue("Location").orElse("")).endsWith("/admin-home");

            HttpResponse<String> small = upload(1000, false);
            assertThat(small.statusCode()).isEqualTo(302);
            assertThat(small.headers().firstValue("Location").orElse("")).endsWith("/employees");

            HttpResponse<String> tooLarge = upload(1_200_000, false);
            assertThat(tooLarge.statusCode()).isEqualTo(413);
            assertThat(tooLarge.body()).contains("Tệp gửi lên quá lớn").contains("1MB").doesNotContain("tải lại trang");

            // Vượt xa giới hạn: máy chủ vẫn phải nhận hết rồi trả lời, không ngắt kết nối giữa chừng (max-swallow-size)
            HttpResponse<String> wayTooLarge = upload(12_000_000, false);
            assertThat(wayTooLarge.statusCode()).isEqualTo(413);
            assertThat(wayTooLarge.body()).contains("Tệp gửi lên quá lớn");

            // Chưa đăng nhập: không đọc tệp, đưa về trang đăng nhập
            cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals("JSESSIONID")).toList()
                    .forEach(c -> cookies.getCookieStore().remove(null, c));
            HttpResponse<String> anonymous = upload(1_200_000, false);
            assertThat(anonymous.statusCode()).isEqualTo(302);
            assertThat(anonymous.headers().firstValue("Location").orElse("")).endsWith("/login?expired");
            HttpResponse<String> anonymousSmall = upload(1000, false);
            assertThat(anonymousSmall.headers().firstValue("Location").orElse("")).endsWith("/login?expired");
        } finally {
            appUserRepository.delete(user);
        }
    }

    @Test
    void maNamOHeaderThiSpringMvcTuBaoNhuCu() throws Exception {
        AppUser user = new AppUser(USERNAME, "Zq Upload", "ROLE_ADMIN");
        user.setPassword(passwordEncoder.encode("matkhau-thu"));
        user = appUserRepository.save(user);
        try {
            send(request("/login").GET());
            send(request("/login").header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString("username=" + USERNAME + "&password=matkhau-thu&_csrf=" + token())));
            // Mã nằm ở header (fetch) thì qua bộ lọc CSRF, Spring MVC tự báo như trước nay
            HttpResponse<String> viaHeader = upload(1_200_000, true);
            assertThat(viaHeader.statusCode()).isEqualTo(413);
        } finally {
            appUserRepository.delete(user);
        }
    }

    private HttpResponse<String> upload(int size, boolean tokenInHeader) throws Exception {
        String body = "--zq\r\nContent-Disposition: form-data; name=\"_csrf\"\r\n\r\n" + token()
                + "\r\n--zq\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.txt\"\r\n"
                + "Content-Type: text/plain\r\n\r\n" + "x".repeat(size) + "\r\n--zq--\r\n";
        HttpRequest.Builder request = request("/employees/import")
                .header("Content-Type", "multipart/form-data; boundary=zq")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (tokenInHeader) request.header("X-HELPDESK-XSRF", token());
        return send(request);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).header("Accept", "text/html");
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String token() {
        return cookies.getCookieStore().getCookies().stream()
                .filter(c -> c.getName().equals("HELPDESK-XSRF")).findFirst().orElseThrow().getValue();
    }
}

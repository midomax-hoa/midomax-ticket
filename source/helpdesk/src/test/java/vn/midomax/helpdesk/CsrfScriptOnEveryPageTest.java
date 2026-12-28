package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Trang nào có form POST hoặc fetch/$.ajax ghi dữ liệu đều phải nạp script gắn mã CSRF, trước mọi script khác. */
class CsrfScriptOnEveryPageTest {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates");
    private static final Path STATIC = Path.of("src/main/resources/static");
    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final Pattern INCLUDE = Pattern.compile("~\\{\\s*([\\w/-]+)\\s*::");
    private static final Pattern LOCAL_JS = Pattern.compile("<script[^>]*src=\"(?:@\\{)?(/js/[\\w.-]+\\.js)");
    private static final Pattern WRITES = Pattern.compile(
            "(method|type)\\s*[=:]\\s*[\"'](post|put|delete|patch)[\"']|\\$\\.post\\(", Pattern.CASE_INSENSITIVE);
    private static final Pattern CSRF_SCRIPT = Pattern.compile(
            "page-transition-head\\s*::\\s*tags|/js/csrf-token-attach-to-requests\\.js");
    /** File cũ không controller nào dùng. */
    private static final Pattern UNUSED = Pattern.compile("work-reports_.*|extracted-modals\\.html");

    @Test
    void trangCoGhiDuLieuPhaiNapScriptGanMa() throws IOException {
        assertThat(read(TEMPLATES.resolve("fragments/page-transition-head.html")))
                .contains("/js/csrf-token-attach-to-requests.js");

        List<Path> pages;
        try (Stream<Path> files = Files.list(TEMPLATES)) {
            pages = files.filter(p -> p.toString().endsWith(".html"))
                    .filter(p -> !UNUSED.matcher(p.getFileName().toString()).matches()).toList();
        }
        List<String> writing = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (Path page : pages) {
            String html = read(page);
            if (!html.contains("<body") || !WRITES.matcher(withIncludes(page, new HashSet<>())).find()) continue;
            writing.add(page.getFileName().toString());
            Matcher script = CSRF_SCRIPT.matcher(html);
            int firstScript = html.indexOf("<script");
            // "+ 200": thẻ <script> đầu tiên có thể chính là script gắn mã (login.html)
            if (!script.find() || (firstScript >= 0 && script.start() > firstScript + 200)) {
                missing.add(page.getFileName().toString());
            }
        }
        assertThat(writing).contains("login.html", "work-reports.html", "user-management.html", "attendance-checkin.html");
        assertThat(missing).as("thiếu script CSRF, hoặc nạp sau script khác").isEmpty();
    }

    /** Nội dung trang gộp cả fragment và file JS riêng mà nó nạp. */
    private static String withIncludes(Path file, Set<Path> seen) throws IOException {
        if (!seen.add(file) || !Files.exists(file)) return "";
        String text = read(file);
        StringBuilder all = new StringBuilder(text);
        for (Matcher m = INCLUDE.matcher(text); m.find(); ) all.append(withIncludes(TEMPLATES.resolve(m.group(1) + ".html"), seen));
        for (Matcher m = LOCAL_JS.matcher(text); m.find(); ) {
            if (!m.group(1).contains("csrf-token")) all.append(withIncludes(STATIC.resolve(m.group(1).substring(1)), seen));
        }
        return all.toString();
    }

    private static String read(Path file) throws IOException {
        return COMMENT.matcher(Files.readString(file)).replaceAll("");
    }
}

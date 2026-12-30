package vn.midomax.helpdesk;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

/**
 * JSON nhúng thẳng vào thẻ script của trang (tính ở th:with rồi in bằng [(...)]). Cách ghi sẵn của Thymeleaf giữ nguyên
 * dấu "<", nên một tiêu đề chứa "<!--<script>" làm trình duyệt nuốt phần còn lại của trang; ở đây dấu đó thành mã Unicode.
 */
@Component("inlineScriptJson")
public class InlineScriptJson {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public String of(Object value) {
        try {
            // Các ký tự này chỉ có thể nằm trong chuỗi JSON nên thay thẳng được
            return MAPPER.writeValueAsString(value).replace("<", "\\u003C").replace(">", "\\u003E").replace("&", "\\u0026")
                    .replace("\u2028", "\\u2028").replace("\u2029", "\\u2029");
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Không ghi được dữ liệu ra trang", e);
        }
    }
}

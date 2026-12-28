package vn.midomax.helpdesk;

import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.setup.ConfigurableMockMvcBuilder;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * MockMvc do Spring Boot dựng (@AutoConfigureMockMvc) tự kèm mã CSRF, giống trình duyệt đã nạp script.
 * Test về chính CSRF phải tự dựng MockMvc, xem CsrfProtectionTest.
 */
@Component
class DefaultCsrfTokenMockMvcCustomizer implements MockMvcBuilderCustomizer {

    @Override
    public void customize(ConfigurableMockMvcBuilder<?> builder) {
        builder.defaultRequest(get("/").with(csrf().asHeader()));
    }
}

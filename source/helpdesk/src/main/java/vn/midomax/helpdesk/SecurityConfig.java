package vn.midomax.helpdesk;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import vn.midomax.helpdesk.security.CsrfRejectedHandler;
import vn.midomax.helpdesk.security.CustomAuthenticationSuccessHandler;
import vn.midomax.helpdesk.security.MaskedOrCookieCsrfTokenRequestHandler;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Autowired
    private CustomOidcUserService customOidcUserService;

    @Autowired
    private CustomUserDetailsService customUserDetailsService;

    @Autowired
    private CustomAuthenticationSuccessHandler customAuthenticationSuccessHandler;

    @Autowired
    private CsrfRejectedHandler csrfRejectedHandler;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .authenticationProvider(authenticationProvider())
            // Chống giả mạo yêu cầu (CSRF). Mã nằm trong cookie để JS đọc được mã MỚI NHẤT lúc gửi: mở nhiều
            // tab, đăng nhập lại, trang login để qua đêm vẫn dùng được (js/csrf-token-attach-to-requests.js).
            .csrf(csrf -> csrf
                .csrfTokenRepository(csrfTokenRepository())
                .csrfTokenRequestHandler(new MaskedOrCookieCsrfTokenRequestHandler())
            )
            .exceptionHandling(ex -> ex.accessDeniedHandler(csrfRejectedHandler))
            .authorizeHttpRequests(auth -> auth
                // /api/notifications KHÔNG được để permitAll: nội dung chuông là tiêu đề
                // ticket, báo cáo, tình trạng đơn nghỉ — phải đăng nhập mới đọc được.
                .requestMatchers("/login", "/three-demo", "/css/**", "/js/**", "/images/**", "/uploads/**").permitAll()
                // Quản lý user (trang + API) chỉ dành cho Admin. Phải đứng trước /admin-home
                // vì luật khớp theo thứ tự, luật đầu tiên trúng sẽ thắng.
                .requestMatchers("/admin/**", "/api/admin/**").hasRole("ADMIN")
                // Trang chủ sau đăng nhập của Admin và IT.
                .requestMatchers("/admin-home").hasAnyRole("ADMIN", "IT")
                // Các phân hệ giới hạn (/assets, /expenses, /employees, /attendance, /work-reports):
                // chỉ cần đăng nhập ở tầng này; quyền thật do ModuleAccessInterceptor quyết định
                // theo role CỘNG ma trận "Phân hệ theo phòng ban" (cấu hình trong Quản lý User).
                .requestMatchers("/assets/**", "/expenses/**", "/employees/**",
                                 "/attendance/**", "/work-reports/**").authenticated()
                // Sửa/phân công/xoá ticket: chỉ ADMIN/IT/MANAGER. ROLE_USER chỉ được
                // tạo (/ticket/create) và xem ticket của mình. Phạm vi chi tiết cho IT
                // (chỉ ticket trong nhóm) do TicketController tự kiểm tra thêm.
                .requestMatchers("/ticket/update", "/ticket/update-inline", "/ticket/assign", "/ticket/delete/**")
                    .hasAnyRole("ADMIN", "IT", "MANAGER")
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .successHandler(customAuthenticationSuccessHandler)
                .permitAll()
            )
            .oauth2Login(oauth2 -> oauth2
                .loginPage("/login")
                .successHandler(customAuthenticationSuccessHandler)
                .userInfoEndpoint(userInfo -> userInfo
                    .oidcUserService(customOidcUserService)
                )
                .permitAll()
            )
            .logout(logout -> logout
                // Bật CSRF thì Spring chỉ nhận POST /logout; khai rõ để link "Đăng xuất" (GET) ở sidebar vẫn chạy.
                .logoutRequestMatcher(PathPatternRequestMatcher.withDefaults().matcher("/logout"))
                .logoutSuccessUrl("/login?logout")
                .permitAll()
            );
        
        return http.build();
    }

    /** Cookie tự có cờ Secure khi vào bằng https (sau Traefik nhờ X-Forwarded-Proto), http localhost thì không. */
    private static CookieCsrfTokenRepository csrfTokenRepository() {
        CookieCsrfTokenRepository repository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        // Tên riêng: XSRF-TOKEN là tên mặc định của Laravel / Angular, app khác ở *.midomax.vn có thể ghi đè
        repository.setCookieName("HELPDESK-XSRF");
        repository.setHeaderName("X-HELPDESK-XSRF");
        repository.setCookieCustomizer(cookie -> cookie.sameSite("Lax"));
        return repository;
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(customUserDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}

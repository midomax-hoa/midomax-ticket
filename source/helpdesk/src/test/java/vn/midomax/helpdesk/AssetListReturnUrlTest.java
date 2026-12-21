package vn.midomax.helpdesk;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;

/** Lưu / thao tác trên trang tài sản xong thì quay về đúng bộ lọc + trang đang xem. */
class AssetListReturnUrlTest {

    @AfterEach
    void clear() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void suaXongVeDungBoLocVaTrang() {
        assertThat(AssetListReturnUrl.of("?categoryId=3&keyword=M%C3%A1y+in&page=2", 9, null))
                .isEqualTo("/assets?categoryId=3&keyword=M%C3%A1y%20in&page=2");
    }

    @Test
    void boThamSoLaVaKhongCoThiVeTrangDuPhong() {
        assertThat(AssetListReturnUrl.of("?statusDoc=5&next=https://evil.com&page=4", 9, null)).isEqualTo("/assets?page=4");
        assertThat(AssetListReturnUrl.of("", 7, null)).isEqualTo("/assets?page=7");
        assertThat(AssetListReturnUrl.of(null, 7, "statusDoc=5&docType=REPAIR")).isEqualTo("/assets?page=7&statusDoc=5&docType=REPAIR");
    }

    @Test
    void thaoTacKhacLayTheoTrangDangXem() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
        assertThat(AssetListReturnUrl.back()).isEqualTo("/assets");

        req.addHeader("Referer", "https://ticket.midomax.vn/assets?categoryId=4&status=H%E1%BB%8Fng&page=3");
        assertThat(AssetListReturnUrl.back()).isEqualTo("/assets?categoryId=4&status=H%E1%BB%8Fng&page=3");

        MockHttpServletRequest other = new MockHttpServletRequest();
        other.addHeader("Referer", "https://evil.com/phish?page=2");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(other));
        assertThat(AssetListReturnUrl.back()).isEqualTo("/assets");
    }
}

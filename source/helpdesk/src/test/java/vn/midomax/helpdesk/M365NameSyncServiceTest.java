package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Cập nhật họ tên từ 365: chỉ đổi tên tài khoản 365, giữ nguyên phòng ban / quyền, bỏ qua user local. */
class M365NameSyncServiceTest {

    private static AppUser m365(String email, String name, String dept) {
        AppUser u = new AppUser(email, name, "ROLE_USER");
        u.setAuthSource(AppUser.SOURCE_M365);
        u.setDepartment(dept);
        return u;
    }

    @Test
    void renamesOnlyM365AccountsAndKeepsDepartment() {
        AppUser renamed = m365("tinnt@midomax.vn", "Tín cũ", "ITD");
        AppUser same = m365("an@midomax.vn", "Nguyễn An", "MKT");
        AppUser byPrefix = m365("binh@midomax.com.vn", "Bình", null); // 365 dùng domain khác, khớp theo phần trước @
        AppUser gone = m365("nghiviec@midomax.vn", "Đã nghỉ", "B2B");
        AppUser local = new AppUser("admin", "Quản trị", "ROLE_ADMIN");
        local.setAuthSource(AppUser.SOURCE_LOCAL);

        List<Map<String, String>> graph = List.of(
                Map.of("email", "TinNT@midomax.vn", "fullName", "Nguyễn Thành Tín", "department", "Marketing"),
                Map.of("email", "an@midomax.vn", "fullName", "Nguyễn An", "department", ""),
                Map.of("email", "binh@midomax.vn", "fullName", " Trần Bình ", "department", ""),
                Map.of("email", "admin@midomax.vn", "fullName", "Admin 365", "department", ""));

        M365NameSyncService.Result r = M365NameSyncService.applyNames(
                List.of(renamed, same, byPrefix, gone, local), graph);

        assertThat(renamed.getFullName()).isEqualTo("Nguyễn Thành Tín");
        assertThat(renamed.getDepartment()).isEqualTo("ITD"); // phòng ban app giữ nguyên dù 365 ghi Marketing
        assertThat(byPrefix.getFullName()).isEqualTo("Trần Bình");
        assertThat(same.getFullName()).isEqualTo("Nguyễn An");
        assertThat(local.getFullName()).isEqualTo("Quản trị"); // user local không bị đổi
        assertThat(gone.getFullName()).isEqualTo("Đã nghỉ");

        assertThat(r.checked()).isEqualTo(4);
        assertThat(r.changes()).hasSize(2).anySatisfy(c -> assertThat(c).contains("Tín cũ → Nguyễn Thành Tín"));
        assertThat(r.notFound()).containsExactly("nghiviec@midomax.vn");
    }

    @Test
    void doesNotGuessWhenPrefixBelongsToSeveralPeopleOrNameIsBlank() {
        AppUser oldTin = m365("tin@midomax.vn", "Tín (đã nghỉ)", null);   // không còn trên 365
        AppUser blank = m365("hoa@midomax.vn", "Hoa", null);              // 365 có email nhưng không có tên
        AppUser viaUpn = m365("lan@midomax.onmicrosoft.com", "Lan cũ", null); // app lưu UPN, mail là alias

        List<Map<String, String>> graph = List.of(
                Map.of("email", "tin@kamito.vn", "fullName", "Tín Kamito", "upn", "tin@kamito.vn"),
                Map.of("email", "tin@midomax.com.vn", "fullName", "Tín khác", "upn", "tin@midomax.com.vn"),
                Map.of("email", "hoa@midomax.vn", "fullName", "", "upn", "hoa@midomax.vn"),
                Map.of("email", "hoa@kamito.vn", "fullName", "Hoa Kamito", "upn", "hoa@kamito.vn"),
                Map.of("email", "lan.nguyen@midomax.vn", "fullName", "Nguyễn Lan", "upn", "lan@midomax.onmicrosoft.com"));

        M365NameSyncService.Result r = M365NameSyncService.applyNames(List.of(oldTin, blank, viaUpn), graph);

        assertThat(oldTin.getFullName()).isEqualTo("Tín (đã nghỉ)"); // 2 người cùng "tin" → không đoán
        assertThat(blank.getFullName()).isEqualTo("Hoa");            // khớp đúng email, tên trống → giữ nguyên
        assertThat(viaUpn.getFullName()).isEqualTo("Nguyễn Lan");    // khớp theo UPN
        assertThat(r.changes()).hasSize(1);
        assertThat(r.notFound()).isEmpty();
    }
}

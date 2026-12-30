package vn.midomax.helpdesk.tet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Công tắc hẹn ngày, âm lịch, lịch nghỉ và chữ theo giai đoạn của giao diện Tết. */
class TetThemeTest {

    /** 08:30 giờ Việt Nam. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-01-20T01:30:00Z"), ZoneId.of("UTC"));

    private static TetTheme on(String today) {
        return new TetTheme("true", "2026-12-29", "2027-03-15", today, CLOCK);
    }

    @ParameterizedTest
    @CsvSource({"2026-12-28,false", "2026-12-29,true", "2027-03-14,true", "2027-03-15,false"})
    void batTuNgayStartDenTruocNgayReturn(String today, boolean active) {
        assertThat(on(today).isActive()).isEqualTo(active);
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "FALSE", "0", "no", " off "})
    void tatBangCauHinh(String enabled) {
        TetTheme off = new TetTheme(enabled, "", "", "2027-01-20", CLOCK);
        assertThat(off.isActive()).isFalse();
        assertThat(off.isLucky()).isFalse();
        assertThat(off.isHolidayNotice()).isFalse();
        assertThat(off.isHoliday(LocalDate.of(2027, 2, 6))).isFalse();
    }

    @Test
    void cauHinhTrongDungMacDinhVaDongHoVietNam() {
        TetTheme theme = new TetTheme("true", "", "", "", CLOCK);
        assertThat(theme.getToday()).isEqualTo("2027-01-20");
        assertThat(theme.isActive()).isTrue();
        // 17:00 UTC đã là ngày hôm sau ở Việt Nam
        Clock late = Clock.fixed(Instant.parse("2027-03-14T17:00:00Z"), ZoneId.of("UTC"));
        assertThat(new TetTheme("true", "", "", "", late).isActive()).isFalse();
    }

    @Test
    void ngaySaiDinhDangThiDungMacDinhChuKhongLamAppChet() {
        assertThat(new TetTheme("true", "29/12/2026", "15/03/2027", "2027-03-14", CLOCK).isActive()).isTrue();
        assertThat(new TetTheme("true", "29/12/2026", "15/03/2027", "2027-03-15", CLOCK).isActive()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"2027-02-05,BEFORE", "2027-02-06,DURING", "2027-02-20,DURING", "2027-02-21,AFTER"})
    void giaiDoan(String today, TetStage stage) {
        assertThat(on(today).getStage()).isEqualTo(stage);
    }

    @Test
    void demNguoc() {
        assertThat(on("2027-01-20").getDaysLeft()).isEqualTo(16);
        assertThat(on("2027-02-05").getDaysLeft()).isZero();
        assertThat(on("2027-02-10").getDaysLeft()).isZero();
        assertThat(on("2027-01-20").getCountdown()).isEqualTo(new TetCountdown(16, 15, 30));
        assertThat(on("2027-02-06").getCountdown()).isEqualTo(new TetCountdown(0, 0, 0));
        assertThat(on("2027-01-20").getNewYearMoment()).isEqualTo("2027-02-06T00:00:00+07:00");
    }

    @ParameterizedTest
    @CsvSource({
            "2026-12-29,21 tháng 11", "2027-01-08,Mùng 1 tháng Chạp", "2027-01-20,13 tháng Chạp",
            "2027-02-05,29 tháng Chạp", "2027-02-06,Mùng 1 tháng Giêng", "2027-02-10,Mùng 5 tháng Giêng",
            "2027-02-20,Rằm tháng Giêng", "2027-03-08,Mùng 1 tháng 2"})
    void amLich(String today, String text) {
        assertThat(on(today).getLunarText()).isEqualTo(text);
    }

    @Test
    void ngoaiBangAmLichTraChuoiRong() {
        for (String today : new String[]{"2026-12-08", "2028-01-01"}) {
            assertThat(on(today).getLunarText()).isEmpty();
            assertThat(on(today).getLunarMonthName()).isEmpty();
            assertThat(on(today).getLunarDay()).isZero();
            assertThat(on(today).getKicker()).doesNotEndWith("· ");
        }
    }

    @Test
    void chuNgayThang() {
        TetTheme theme = on("2027-01-20");
        assertThat(theme.getSolarText()).isEqualTo("Thứ Tư, 20/01/2027");
        assertThat(theme.getKicker()).isEqualTo("Thứ Tư · 20/01/2027 · 13 tháng Chạp");
        assertThat(theme.getLunarDay()).isEqualTo(13);
        assertThat(theme.getLunarMonthName()).isEqualTo("tháng Chạp");
    }

    @ParameterizedTest
    @CsvSource({
            "2027-02-03,''", "2027-02-04,28 Tết", "2027-02-05,29 Tết", "2027-02-06,Mùng 1",
            "2027-02-10,Mùng 5", "2027-02-11,''"})
    void lichNghiTet(LocalDate date, String label) {
        TetTheme theme = on("2027-01-20");
        assertThat(theme.holidayLabel(date)).isEqualTo(label);
        assertThat(theme.isHoliday(date)).isEqualTo(!label.isEmpty());
    }

    @Test
    void nhacLichNghiToiHetNgayNghiCuoi() {
        assertThat(on("2027-02-10").isHolidayNotice()).isTrue();
        assertThat(on("2027-02-11").isHolidayNotice()).isFalse();
        assertThat(on("2027-01-20").getHolidayText()).isEqualTo("04/02 (28 Tết) đến hết 10/02 (Mùng 5)");
    }

    @ParameterizedTest
    @CsvSource({
            "2027-01-20,Còn 16 ngày đến Giao thừa,Giao thừa còn,16 ngày",
            "2027-02-05,Đêm nay Giao thừa,Đêm nay,Giao thừa",
            "2027-02-10,Mùng 5 tháng Giêng,Hôm nay,Mùng 5",
            "2027-02-17,12 tháng Giêng,Hôm nay,12 Giêng",
            "2027-02-20,Rằm tháng Giêng,Hôm nay,Rằm",
            "2027-02-21,16 tháng Giêng,Xuân,Đinh Mùi"})
    void daiTetVaNhanDangNhap(String today, String ribbon, String label, String value) {
        TetTheme theme = on(today);
        assertThat(theme.loginRibbon()).isEqualTo(ribbon);
        assertThat(theme.stripLabel()).isEqualTo(label);
        assertThat(theme.stripValue()).isEqualTo(value);
    }

    @Test
    void loiChucTheoGiaiDoan() {
        assertThat(on("2027-01-20").greeting()).isEqualTo("Chúc bạn việc gọn trước Tết, về nhà thật vui.");
        assertThat(on("2027-02-06").greeting()).isEqualTo("Chúc bạn năm Đinh\u00A0Mùi khỏe mạnh, lộc về đầy nhà.");
        assertThat(on("2027-02-21").greeting()).isEqualTo("Chúc bạn năm Đinh\u00A0Mùi khỏe mạnh, việc hanh thông.");
    }

    @Test
    void chuDaiTetTheoNhomTrang() {
        for (String page : new String[]{"tools", "licenses", "software-licenses"}) {
            assertThat(on("2027-01-20").stripLine(page)).isEqualTo("Vạn sự như ý, an khang thịnh vượng");
        }
        for (String page : new String[]{"checkin", "my-attendance", "attendance", "timesheet",
                "leave-requests", "gps-locations", "gps-perms"}) {
            assertThat(on("2027-01-20").stripLine(page)).isEqualTo("Nghỉ Tết sum vầy, trở lại bứt tốc");
            assertThat(on("2027-02-10").stripLine(page)).isEqualTo("Nghỉ Tết sum vầy, trở lại bứt tốc");
            assertThat(on("2027-02-21").stripLine(page)).isEqualTo("Đầu năm đúng giờ, cả năm hanh thông");
        }
        for (String page : new String[]{"ticket", "", null}) {
            assertThat(on("2027-01-20").stripLine(page)).isEqualTo("Việc gọn trước Tết, thảnh thơi đón xuân");
            assertThat(on("2027-02-10").stripLine(page)).isEqualTo("Khai xuân suôn sẻ, việc vào guồng êm");
            assertThat(on("2027-02-21").stripLine(page)).isEqualTo("Khai xuân suôn sẻ, việc vào guồng êm");
        }
        assertThat(on("2027-01-20").rootStyle("ticket")).isEqualTo(":root{--tet-loi:\"Việc gọn trước Tết, "
                + "thảnh thơi đón xuân\";--tet-nhan:\"Giao thừa còn\";--tet-so:\"16 ngày\""
                + ";--tet-den:url('/images/tet-2027/den-long-phuc.svg')}");
    }

    @Test
    void denLongChiMangSauChuVaDuHinh() {
        assertThat(Set.copyOf(TetStageTexts.LANTERNS.values())).containsExactlyInAnyOrder("phuc", "loc", "tho", "tai", "phu", "quy")
                .allSatisfy(word ->
                assertThat(getClass().getResource("/static/images/tet-2027/den-long-" + word + ".svg")).as(word).isNotNull());
        assertThat(on("2027-01-20").rootStyle("expenses")).contains("den-long-tai.svg");
        assertThat(TetStageTexts.lantern(null)).isEqualTo("phuc");
        assertThat(TetStageTexts.lantern("trang-la")).isEqualTo("phuc");
    }

    @Test
    void trangDauTrangChatThiKhongTreoChumDen() {
        assertThat(on("2027-01-20").rootStyle("leave-requests")).endsWith("den-long-quy.svg');--tet-chum-den:none}");
        assertThat(on("2027-01-20").rootStyle("dashboard")).doesNotContain("--tet-chum-den");
        assertThat(on("2027-01-20").rootStyle(null)).doesNotContain("--tet-chum-den");
    }

    @Test
    void locChiToiHetRam() {
        assertThat(on("2027-02-20").isLucky()).isTrue();
        assertThat(on("2027-02-21").isLucky()).isFalse();
        assertThat(on("2026-12-28").isLucky()).isFalse();
    }
}

package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Luật ngày tháng của tính năng gia hạn: tính hạn kế tiếp, trạng thái cảnh báo, và
 * trạng thái bảo hành tài sản. Thuần tính toán nên test không cần Spring.
 */
class RenewalAlertAndWarrantyTest {

    // ===== RenewalCycle.nextFrom =====

    @Test
    void chuKyThangKepVeNgayCuoiThangNgan() {
        assertThat(RenewalCycle.MONTHLY.nextFrom(LocalDate.of(2026, 1, 31)))
                .as("31/01 + 1 tháng phải ra 28/02, không được lỗi")
                .isEqualTo(LocalDate.of(2026, 2, 28));
    }

    @Test
    void chuKyNamNhuanKepDung() {
        assertThat(RenewalCycle.YEARLY.nextFrom(LocalDate.of(2028, 2, 29)))
                .isEqualTo(LocalDate.of(2029, 2, 28));
    }

    @Test
    void chuKyQuyCongBaThang() {
        assertThat(RenewalCycle.QUARTERLY.nextFrom(LocalDate.of(2026, 11, 30)))
                .isEqualTo(LocalDate.of(2027, 2, 28));
    }

    /** ONE_TIME không có kỳ kế tiếp — phải trả lại nguyên mốc để người dùng nhập tay. */
    @Test
    void chuKyMotLanKhongTuDayNgay() {
        LocalDate base = LocalDate.of(2026, 5, 10);
        assertThat(RenewalCycle.ONE_TIME.nextFrom(base)).isEqualTo(base);
    }

    @Test
    void nextFromChiuDuocNull() {
        assertThat(RenewalCycle.YEARLY.nextFrom(null)).isNull();
    }

    // ===== Quy đổi chi phí =====

    /** Chia nguyên sẽ làm chi/tháng nhân 12 không khớp chi phí gốc. */
    @Test
    void chiPhiThangLamTronChuKhongChiaNguyen() {
        SoftwareLicense r = new SoftwareLicense();
        r.setRenewCycle(RenewalCycle.YEARLY.name());
        r.setCostAmount(12_500_000L);
        assertThat(r.getMonthlyCost()).isEqualTo(1_041_667L);
    }

    @Test
    void khoanMuaDutKhongTinhVaoChiDinhKy() {
        SoftwareLicense r = new SoftwareLicense();
        r.setRenewCycle(RenewalCycle.ONE_TIME.name());
        r.setCostAmount(50_000_000L);
        assertThat(r.getMonthlyCost()).isZero();
    }

    // ===== Trạng thái khoản gia hạn =====

    @Test
    void trangThaiTheoMocNhacRiengCuaTungKhoan() {
        LocalDate today = LocalDate.of(2026, 6, 1);
        SoftwareLicense r = new SoftwareLicense();
        r.setActive(Boolean.TRUE);
        r.setType(RenewalType.MANG.name());
        r.setAlertDays(7);

        r.setExpiryDate(today.plusDays(20));
        assertThat(RenewalStatusCalculator.statusOf(r, today))
                .as("nhắc trước 7 ngày thì còn 20 ngày vẫn là bình thường").isEqualTo("OK");

        r.setExpiryDate(today.plusDays(5));
        assertThat(RenewalStatusCalculator.statusOf(r, today)).isEqualTo("EXPIRING");

        r.setExpiryDate(today.minusDays(1));
        assertThat(RenewalStatusCalculator.statusOf(r, today)).isEqualTo("EXPIRED");
    }

    /** alertDays = 0 là hợp lệ: chỉ cảnh báo đúng ngày hết hạn, không bị ép về 30. */
    @Test
    void nhacTruocKhongNgayLaHopLe() {
        LocalDate today = LocalDate.of(2026, 6, 1);
        SoftwareLicense r = new SoftwareLicense();
        r.setActive(Boolean.TRUE);
        r.setType(RenewalType.MANG.name());
        r.setAlertDays(0);
        assertThat(r.getAlertDays()).isZero();

        r.setExpiryDate(today.plusDays(3));
        assertThat(RenewalStatusCalculator.statusOf(r, today)).isEqualTo("OK");

        r.setExpiryDate(today);
        assertThat(RenewalStatusCalculator.statusOf(r, today)).isEqualTo("EXPIRING");
    }

    @Test
    void khoanNgungTheoDoiKhongCanhBaoNua() {
        LocalDate today = LocalDate.of(2026, 6, 1);
        SoftwareLicense r = new SoftwareLicense();
        r.setActive(Boolean.FALSE);
        r.setExpiryDate(today.minusDays(100));
        assertThat(RenewalStatusCalculator.statusOf(r, today)).isEqualTo("INACTIVE");
    }

    /** Cấp vượt số mua chỉ có nghĩa với license phần mềm, không áp cho gói cước mạng. */
    @Test
    void capVuotSoMuaChiApDungChoPhanMem() {
        LocalDate today = LocalDate.of(2026, 6, 1);
        SoftwareLicense sw = new SoftwareLicense();
        sw.setActive(Boolean.TRUE);
        sw.setType(RenewalType.PHAN_MEM.name());
        sw.setPurchasedQty(5);
        sw.setAssignedQty(8);
        assertThat(RenewalStatusCalculator.statusOf(sw, today)).isEqualTo("OVER");

        sw.setType(RenewalType.MANG.name());
        assertThat(RenewalStatusCalculator.statusOf(sw, today)).isEqualTo("OK");
    }

    @Test
    void khoanKhongThoiHanKhongBaoGioCanhBao() {
        LocalDate today = LocalDate.of(2026, 6, 1);
        SoftwareLicense r = new SoftwareLicense();
        r.setActive(Boolean.TRUE);
        r.setType(RenewalType.MANG.name());
        r.setExpiryDate(null);
        assertThat(RenewalStatusCalculator.statusOf(r, today)).isEqualTo("OK");
        assertThat(RenewalStatusCalculator.daysLeft(null, today)).isNull();
        assertThat(RenewalStatusCalculator.daysLeftText(null, today)).isEqualTo("Không thời hạn");
    }

    @Test
    void moTaSoNgayConLai() {
        LocalDate today = LocalDate.of(2026, 6, 1);
        assertThat(RenewalStatusCalculator.daysLeftText(today.plusDays(9), today)).isEqualTo("Còn 9 ngày");
        assertThat(RenewalStatusCalculator.daysLeftText(today, today)).isEqualTo("Hết hạn hôm nay");
        assertThat(RenewalStatusCalculator.daysLeftText(today.minusDays(4), today)).isEqualTo("Quá hạn 4 ngày");
    }

    // ===== Bảo hành tài sản =====

    @Test
    void trangThaiBaoHanhTaiSan() {
        LocalDate today = LocalDate.of(2026, 6, 1);
        assertThat(AssetWarranty.statusOf(null, today))
                .as("không nhập ngày = không theo dõi bảo hành").isEqualTo("NONE");
        assertThat(AssetWarranty.statusOf(today.minusDays(1), today)).isEqualTo("EXPIRED");
        assertThat(AssetWarranty.statusOf(today.plusDays(15), today)).isEqualTo("EXPIRING");
        assertThat(AssetWarranty.statusOf(today.plusDays(300), today)).isEqualTo("OK");
    }

    @Test
    void asseCoNgayBaoHanhThiBaoTrangThaiQuaEntity() {
        Asset a = new Asset();
        assertThat(a.getWarrantyStatus()).isEqualTo("NONE");
        assertThat(a.getWarrantyExpiryStr()).isEmpty();

        a.setWarrantyExpiry(LocalDate.now().minusDays(2));
        assertThat(a.getWarrantyStatus()).isEqualTo("EXPIRED");
        assertThat(a.getWarrantyExpiryInput()).isEqualTo(LocalDate.now().minusDays(2).toString());
    }

    // ===== Đọc số tiền từ form =====

    @Test
    void docSoTienNguoiDungGoKieuGi() {
        assertThat(MoneyParser.parse("12.500.000")).isEqualTo(12_500_000L);
        assertThat(MoneyParser.parse("12,500,000 đ")).isEqualTo(12_500_000L);
        assertThat(MoneyParser.parse("12 500 000")).isEqualTo(12_500_000L);
        assertThat(MoneyParser.parse("")).isZero();
        assertThat(MoneyParser.parse(null)).isZero();
        assertThat(MoneyParser.parse("abc")).isZero();
    }

    // ===== Enum đọc mã =====

    /** Mã lạ phải trả null để người gọi báo lỗi, không được âm thầm gán mặc định. */
    @Test
    void maLaTraNullChuKhongDoanBua() {
        assertThat(RenewalType.fromCode("KHONG_TON_TAI")).isNull();
        assertThat(RenewalType.fromCode(null)).isNull();
        assertThat(RenewalCycle.fromCode("  ")).isNull();
        assertThat(RenewalType.fromCode(" phan_mem ")).isNull();
        assertThat(RenewalType.fromCode("PHAN_MEM")).isEqualTo(RenewalType.PHAN_MEM);
    }

    @Test
    void nhanTiengVietGiuLaiMaLaDeKhongMatThongTin() {
        assertThat(RenewalType.labelOf("MANG")).isEqualTo("Gói cước mạng");
        assertThat(RenewalType.labelOf("MA_LA")).isEqualTo("MA_LA");
        assertThat(RenewalCycle.labelOf("YEARLY")).isEqualTo("Hàng năm");
    }
}

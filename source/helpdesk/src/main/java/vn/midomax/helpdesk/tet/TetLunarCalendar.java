package vn.midomax.helpdesk.tet;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/** Âm lịch mùa Tết Đinh Mùi, tra theo bảng ngày đầu tháng (không tính bằng thuật toán). */
final class TetLunarCalendar {

    record LunarDate(int day, int month) {

        String monthName() {
            return "tháng " + switch (month) {
                case 1 -> "Giêng";
                case 12 -> "Chạp";
                default -> String.valueOf(month);
            };
        }

        String text() {
            String name = day == 15 ? "Rằm" : day <= 10 ? "Mùng " + day : String.valueOf(day);
            return name + " " + monthName();
        }
    }

    private record MonthStart(LocalDate solar, int month) {
    }

    private static final List<MonthStart> MONTHS = List.of(
            new MonthStart(LocalDate.of(2026, 12, 9), 11),
            new MonthStart(LocalDate.of(2027, 1, 8), 12),
            new MonthStart(LocalDate.of(2027, 2, 6), 1),
            new MonthStart(LocalDate.of(2027, 3, 8), 2),
            new MonthStart(LocalDate.of(2027, 4, 7), 3),
            new MonthStart(LocalDate.of(2027, 5, 6), 4));

    /** Tháng cuối bảng chưa biết đủ hay thiếu, chỉ nhận 29 ngày chắc chắn có. */
    private static final LocalDate END = LocalDate.of(2027, 6, 4);

    private TetLunarCalendar() {
    }

    /** Rỗng khi ngày nằm ngoài bảng. */
    static Optional<LunarDate> of(LocalDate solar) {
        if (solar.isAfter(END)) return Optional.empty();
        for (int i = MONTHS.size() - 1; i >= 0; i--) {
            MonthStart start = MONTHS.get(i);
            if (!solar.isBefore(start.solar())) {
                int day = (int) ChronoUnit.DAYS.between(start.solar(), solar) + 1;
                return Optional.of(new LunarDate(day, start.month()));
            }
        }
        return Optional.empty();
    }
}

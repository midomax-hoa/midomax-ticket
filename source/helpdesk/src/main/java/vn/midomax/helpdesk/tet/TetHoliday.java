package vn.midomax.helpdesk.tet;

import java.time.LocalDate;

/** Lịch nghỉ Tết Đinh Mùi của công ty (28 Tết đến hết Mùng 5). Chỉ để hiển thị, không tham gia tính công. */
final class TetHoliday {

    static final String TEXT = "04/02 (28 Tết) đến hết 10/02 (Mùng 5)";
    static final LocalDate FIRST = LocalDate.of(2027, 2, 4);
    static final LocalDate LAST = LocalDate.of(2027, 2, 10);

    private TetHoliday() {
    }

    static boolean contains(LocalDate date) {
        return !date.isBefore(FIRST) && !date.isAfter(LAST);
    }

    /** "28 Tết", "29 Tết", "Mùng 1".."Mùng 5"; ngoài lịch nghỉ thì rỗng. */
    static String label(LocalDate date) {
        if (!contains(date)) return "";
        return TetLunarCalendar.of(date)
                .map(lunar -> lunar.month() == 12 ? lunar.day() + " Tết" : "Mùng " + lunar.day())
                .orElse("");
    }
}

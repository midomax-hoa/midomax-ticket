package vn.midomax.helpdesk.tet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Set;

/**
 * Công tắc hẹn ngày của giao diện Tết Đinh Mùi 2027. Template đọc qua ${@tetTheme...}.
 * Ngày hôm nay tính lại ở mỗi lần gọi nên qua nửa đêm tự đổi, không cần khởi động lại.
 */
@Component("tetTheme")
public class TetTheme {

    private static final Logger log = LoggerFactory.getLogger(TetTheme.class);
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String NEW_YEAR_MOMENT = "2027-02-06T00:00:00+07:00";
    private static final LocalDate NEW_YEAR_EVE = LocalDate.of(2027, 2, 5);
    private static final LocalDate FULL_MOON = LocalDate.of(2027, 2, 20);
    private static final DateTimeFormatter SOLAR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Set<String> OFF_VALUES = Set.of("false", "0", "no", "off");

    private final boolean enabled;
    private final LocalDate start;
    private final LocalDate returnDate;
    private final LocalDate fixedToday;
    private final Clock clock;

    @Autowired
    public TetTheme(@Value("${app.tet-theme.enabled:true}") String enabled,
                    @Value("${app.tet-theme.start:}") String start,
                    @Value("${app.tet-theme.return-date:}") String returnDate,
                    @Value("${app.tet-theme.today:}") String today) {
        this(enabled, start, returnDate, today, Clock.system(VIETNAM));
    }

    TetTheme(String enabled, String start, String returnDate, String today, Clock clock) {
        this.enabled = !OFF_VALUES.contains(enabled.trim().toLowerCase(Locale.ROOT));
        this.start = date("start", start, LocalDate.of(2026, 12, 29));
        this.returnDate = date("return-date", returnDate, LocalDate.of(2027, 3, 15));
        this.fixedToday = date("today", today, null);
        this.clock = clock.withZone(VIETNAM);
    }

    /** Để trống hoặc gõ sai định dạng thì dùng mặc định: theme trang trí không được làm app không khởi động. */
    private static LocalDate date(String name, String value, LocalDate fallback) {
        if (value.isBlank()) return fallback;
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            log.warn("app.tet-theme.{} phải có dạng yyyy-MM-dd, đang là '{}' nên dùng mặc định {}", name, value, fallback);
            return fallback;
        }
    }

    private LocalDate today() {
        return fixedToday != null ? fixedToday : LocalDate.now(clock);
    }

    public boolean isActive() {
        LocalDate today = today();
        return enabled && !today.isBefore(start) && today.isBefore(returnDate);
    }

    /** Nút lì xì và hái lộc chỉ có tới hết Rằm tháng Giêng. */
    public boolean isLucky() {
        return isActive() && !today().isAfter(FULL_MOON);
    }

    public boolean isHoliday(LocalDate date) {
        return isActive() && TetHoliday.contains(date);
    }

    public String holidayLabel(LocalDate date) {
        return TetHoliday.label(date);
    }

    public String getHolidayText() {
        return TetHoliday.TEXT;
    }

    /** Còn nhắc lịch nghỉ cho tới hết ngày nghỉ cuối. */
    public boolean isHolidayNotice() {
        return isActive() && !today().isAfter(TetHoliday.LAST);
    }

    public TetStage getStage() {
        LocalDate today = today();
        if (!today.isAfter(NEW_YEAR_EVE)) return TetStage.BEFORE;
        return today.isAfter(FULL_MOON) ? TetStage.AFTER : TetStage.DURING;
    }

    public String getToday() {
        return today().toString();
    }

    public String getNewYearMoment() {
        return NEW_YEAR_MOMENT;
    }

    public long getDaysLeft() {
        return Math.max(0, ChronoUnit.DAYS.between(today(), NEW_YEAR_EVE));
    }

    public TetCountdown getCountdown() {
        ZonedDateTime now = today().atTime(LocalTime.now(clock)).atZone(VIETNAM);
        Duration left = Duration.between(now, OffsetDateTime.parse(NEW_YEAR_MOMENT).toZonedDateTime());
        if (left.isNegative()) left = Duration.ZERO;
        return new TetCountdown(left.toDays(), left.toHoursPart(), left.toMinutesPart());
    }

    private String weekday() {
        DayOfWeek day = today().getDayOfWeek();
        return switch (day) {
            case MONDAY -> "Thứ Hai";
            case TUESDAY -> "Thứ Ba";
            case WEDNESDAY -> "Thứ Tư";
            case THURSDAY -> "Thứ Năm";
            case FRIDAY -> "Thứ Sáu";
            case SATURDAY -> "Thứ Bảy";
            case SUNDAY -> "Chủ Nhật";
        };
    }

    public String getSolarText() {
        return weekday() + ", " + today().format(SOLAR);
    }

    public String getKicker() {
        String kicker = weekday() + " · " + today().format(SOLAR);
        String lunar = getLunarText();
        return lunar.isEmpty() ? kicker : kicker + " · " + lunar;
    }

    public String getLunarText() {
        return TetLunarCalendar.of(today()).map(TetLunarCalendar.LunarDate::text).orElse("");
    }

    /** 0 khi ngoài bảng âm lịch. */
    public int getLunarDay() {
        return TetLunarCalendar.of(today()).map(TetLunarCalendar.LunarDate::day).orElse(0);
    }

    public String getLunarMonthName() {
        return TetLunarCalendar.of(today()).map(TetLunarCalendar.LunarDate::monthName).orElse("");
    }

    public String greeting() {
        return TetStageTexts.greeting(getStage());
    }

    public String loginRibbon() {
        if (getStage() != TetStage.BEFORE) return getLunarText();
        return today().equals(NEW_YEAR_EVE) ? "Đêm nay Giao thừa" : "Còn " + getDaysLeft() + " ngày đến Giao thừa";
    }

    public String stripLine(String activePage) {
        return TetStageTexts.stripLine(activePage, getStage());
    }

    public String stripLabel() {
        return switch (getStage()) {
            case BEFORE -> today().equals(NEW_YEAR_EVE) ? "Đêm nay" : "Giao thừa còn";
            case DURING -> "Hôm nay";
            case AFTER -> "Xuân";
        };
    }

    public String stripValue() {
        return switch (getStage()) {
            case BEFORE -> today().equals(NEW_YEAR_EVE) ? "Giao thừa" : getDaysLeft() + " ngày";
            case DURING -> {
                int day = getLunarDay();
                yield day == 15 ? "Rằm" : day <= 10 ? "Mùng " + day : day + " Giêng";
            }
            case AFTER -> "Đinh Mùi";
        };
    }

    /** Biến CSS cho dải chúc trang trong. Giá trị chỉ là hằng số và số ngày, không có dữ liệu người dùng. */
    public String rootStyle(String activePage) {
        return ":root{--tet-loi:\"" + stripLine(activePage) + "\";--tet-nhan:\"" + stripLabel()
                + "\";--tet-so:\"" + stripValue()
                + "\";--tet-den:url('/images/tet-2027/den-long-" + TetStageTexts.lantern(activePage) + ".svg')"
                + (TetStageTexts.hasHangingLanterns(activePage) ? "}" : ";--tet-chum-den:none}");
    }
}

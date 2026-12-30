package vn.midomax.helpdesk.tet;

/** Thời gian còn lại tới Giao thừa. Có getter để template đọc được bằng ${...days}. */
public record TetCountdown(long days, int hours, int minutes) {

    public long getDays() {
        return days;
    }

    public int getHours() {
        return hours;
    }

    public int getMinutes() {
        return minutes;
    }
}

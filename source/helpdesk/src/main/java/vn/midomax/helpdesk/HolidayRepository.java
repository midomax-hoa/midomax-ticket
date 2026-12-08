package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public interface HolidayRepository extends JpaRepository<Holiday, Long> {

    /** Các đợt lễ / làm bù có giao với khoảng ngày cho trước. */
    @Query("SELECT h FROM Holiday h WHERE h.dateFrom <= :to AND h.dateTo >= :from")
    List<Holiday> findOverlapping(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /**
     * Trải các đợt thành map từng ngày -> loại (HOLIDAY/MAKEUP) để tra nhanh khi
     * tính công. Ngày khai trùng nhiều đợt thì ưu tiên NGHỈ LỄ.
     */
    default Map<LocalDate, String> dayTypeMap(LocalDate from, LocalDate to) {
        Map<LocalDate, String> map = new HashMap<>();
        for (Holiday h : findOverlapping(from, to)) {
            for (LocalDate d = h.getDateFrom(); !d.isAfter(h.getDateTo()); d = d.plusDays(1)) {
                if (d.isBefore(from) || d.isAfter(to)) continue;
                if (Holiday.TYPE_HOLIDAY.equals(map.get(d))) continue;
                map.put(d, h.getType());
            }
        }
        return map;
    }
}

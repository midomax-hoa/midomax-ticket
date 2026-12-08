package vn.midomax.helpdesk;

import jakarta.persistence.*;
import java.time.LocalDate;

/**
 * Một đợt ngày đặc biệt trong lịch công, nhập tay theo thông báo nghỉ lễ của
 * Chính phủ từng năm. Lễ nhà nước hay nghỉ nhiều ngày liền (Tết 5-7 ngày) và có
 * thể kèm ngày hoán đổi đi làm bù vào cuối tuần, nên lưu theo KHOẢNG ngày + loại.
 */
@Entity
@Table(name = "attendance_holidays")
public class Holiday {

    /** Nghỉ lễ hưởng nguyên công: không quét máy vẫn tính 1 công, không bị vắng. */
    public static final String TYPE_HOLIDAY = "HOLIDAY";
    /** Làm bù (hoán đổi): ngày nghỉ theo ca nhưng phải đi làm như ngày thường. */
    public static final String TYPE_MAKEUP = "MAKEUP";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    private LocalDate dateFrom;
    private LocalDate dateTo;
    private String type = TYPE_HOLIDAY;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public LocalDate getDateFrom() { return dateFrom; }
    public void setDateFrom(LocalDate dateFrom) { this.dateFrom = dateFrom; }

    public LocalDate getDateTo() { return dateTo; }
    public void setDateTo(LocalDate dateTo) { this.dateTo = dateTo; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
}

package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface RenewalHistoryRepository extends JpaRepository<RenewalHistory, Long> {

    List<RenewalHistory> findByLicenseIdOrderByRenewedAtDesc(Long licenseId);

    /** Tổng tiền đã gia hạn trong một khoảng — trả lời "năm nay tốn bao nhiêu". */
    @Query("SELECT COALESCE(SUM(h.amount), 0) FROM RenewalHistory h "
            + "WHERE h.renewedAt >= :from AND h.renewedAt <= :to")
    long sumAmountBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);
}

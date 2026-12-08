package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SoftwareLicenseRepository extends JpaRepository<SoftwareLicense, Long> {

    List<SoftwareLicense> findAllByOrderByNameAsc();

    /**
     * Danh sách trang /renewals: gấp nhất lên đầu. NULLS LAST vì MySQL sắp NULL lên
     * trước — khoản vĩnh viễn sẽ che mất khoản sắp hết hạn nếu để mặc định.
     */
    @Query("SELECT r FROM SoftwareLicense r ORDER BY r.expiryDate ASC NULLS LAST, r.name ASC")
    List<SoftwareLicense> findAllForRenewalList();

    @Query("SELECT r FROM SoftwareLicense r WHERE r.type = :type "
            + "ORDER BY r.expiryDate ASC NULLS LAST, r.name ASC")
    List<SoftwareLicense> findByTypeForRenewalList(@Param("type") String type);

    /** Nguồn cho scheduler nhắc hạn — chỉ khoản đang dùng và có thời hạn. */
    List<SoftwareLicense> findByActiveTrueAndExpiryDateIsNotNull();
}

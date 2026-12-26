package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmail(String email);
    boolean existsByEmail(String email);

    /**
     * Ứng viên khi tra tài khoản theo tên đăng nhập: email có CHỨA một trong hai chuỗi,
     * xếp theo id. Dùng LOCATE nên "_" và "%" không phải ký tự đại diện. Kết quả rộng
     * hơn luật khớp thật (collation của MySQL bỏ qua hoa/thường và dấu), nên nơi gọi
     * BẮT BUỘC so lại bằng Java. Chỉ có một chuỗi thì truyền nó cho cả hai tham số.
     */
    @Query("select u from AppUser u where locate(:first, lower(u.email)) > 0 "
            + "or locate(:second, lower(u.email)) > 0 order by u.id")
    List<AppUser> findLoginCandidates(@Param("first") String first, @Param("second") String second);

    /** Chỉ lấy email và họ tên, không nạp entity cùng các collection EAGER. */
    @Query("select u.email as email, u.fullName as fullName from AppUser u order by u.id")
    List<NameAndEmail> findAllNamesAndEmails();

    List<AppUser> findByRoleIgnoreCaseOrderByIdAsc(String role);

    interface NameAndEmail {
        String getEmail();
        String getFullName();
    }
}

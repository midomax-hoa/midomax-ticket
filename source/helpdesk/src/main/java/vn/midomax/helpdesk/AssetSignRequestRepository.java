package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AssetSignRequestRepository extends JpaRepository<AssetSignRequest, Long> {

    List<AssetSignRequest> findByTicketId(Long ticketId);

    List<AssetSignRequest> findByStatusOrderByCreatedAtDesc(String status);

    /** Biên bản chờ ký chưa gắn vào ticket nào — dùng cho form tạo ticket. */
    List<AssetSignRequest> findByStatusAndTicketIdIsNullOrderByCreatedAtDesc(String status);

    List<AssetSignRequest> findByAssetDocumentIdInOrSignedDocumentIdIn(List<Long> originalIds, List<Long> signedIds);

    List<AssetSignRequest> findBySignerIdentityAndStatus(String signerIdentity, String status);
}

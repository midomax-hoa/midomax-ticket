-- Ký online biên bản cấp/thu hồi tài sản qua ticket:
--   - IT xuất biên bản "chờ ký" → tạo ticket đính kèm → nhân viên vẽ chữ ký canvas
--   - Ký xong sinh PDF có chữ ký + dòng vết tài khoản, lưu về asset_documents
--   - payload_json là snapshot dữ liệu biên bản lúc xuất để render HTML/PDF không lệch

CREATE TABLE asset_sign_request (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    asset_document_id BIGINT NULL,
    ticket_id BIGINT NULL,
    doc_type VARCHAR(20) NULL,
    signer_identity VARCHAR(200) NULL,
    signer_name VARCHAR(200) NULL,
    manager_identity VARCHAR(200) NULL,
    status VARCHAR(20) NULL,
    signature_png MEDIUMTEXT NULL,
    signed_at DATETIME NULL,
    signed_ip VARCHAR(60) NULL,
    manager_confirmed_at DATETIME NULL,
    signed_document_id BIGINT NULL,
    payload_json LONGTEXT NULL,
    created_at DATETIME NULL,
    created_by VARCHAR(150) NULL,
    INDEX idx_asr_ticket (ticket_id),
    INDEX idx_asr_status (status),
    INDEX idx_asr_signer (signer_identity, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

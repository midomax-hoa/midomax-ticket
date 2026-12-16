package vn.midomax.helpdesk;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Trang /assets/handover-records: hiển thị, lọc, dedupe yêu cầu ký và chặn người không có module ASSETS. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AssetHandoverRecordPageTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AssetRepository assetRepository;
    @Autowired private AssetDocumentRepository documentRepository;
    @Autowired private AssetSignRequestRepository signRequestRepository;

    private MockHttpServletRequestBuilder as(String role, MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + role, "name", role, "email", role + "@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority(role)), token, "name")));
    }

    private AssetDocument doc(Long assetId, String type, String person, String file) {
        AssetDocument d = new AssetDocument();
        d.setAssetId(assetId);
        d.setDocType(type);
        d.setPersonName(person);
        d.setFilePath(file);
        d.setUploadedAt(LocalDateTime.now());
        return documentRepository.save(d);
    }

    @BeforeEach
    void seed() {
        Asset a = new Asset();
        a.setAssetType("ZqLaptop");
        a.setInventoryCode("ZQ-HV-001");
        a = assetRepository.save(a);

        doc(a.getId(), AssetDocument.TYPE_HANDOVER, "Nguyễn Văn Zqa", "/asset-docs/zq-up.pdf");
        doc(a.getId(), AssetDocument.TYPE_RECLAIM, "Trần Thị Zqb", "/asset-docs/zq-reclaim.pdf");

        // Một yêu cầu ký: bản gốc + PDF ký đều là AssetDocument nhưng chỉ ra một dòng
        AssetDocument orig = doc(a.getId(), AssetDocument.TYPE_HANDOVER, null, "/asset-docs/zq-orig.docx");
        AssetDocument signed = doc(a.getId(), AssetDocument.TYPE_HANDOVER, null, "/asset-docs/zq-signed.pdf");
        AssetSignRequest sr = new AssetSignRequest();
        sr.setAssetDocumentId(orig.getId());
        sr.setSignedDocumentId(signed.getId());
        sr.setDocType(AssetDocument.TYPE_HANDOVER);
        sr.setSignerName("Lê Văn Zqc");
        sr.setSignerIdentity("zqc@midomax.vn");
        sr.setStatus(AssetSignRequest.STATUS_DONE);
        sr.setCreatedAt(LocalDateTime.now());
        signRequestRepository.save(sr);
    }

    @Test
    void adminSeesAllRowsAndSignRequestIsNotDuplicated() throws Exception {
        String html = mockMvc.perform(as("ROLE_ADMIN", get("/assets/handover-records")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nguyễn Văn Zqa")))
                .andExpect(content().string(containsString("Trần Thị Zqb")))
                .andExpect(content().string(containsString("Lê Văn Zqc")))
                .andExpect(content().string(containsString("Hoàn tất")))
                .andExpect(content().string(containsString("Biên bản tải lên")))
                .andReturn().getResponse().getContentAsString();
        // Tên người ký xuất hiện ở bảng (1 dòng) + cột "Theo người" (1 lần) = đúng 2, không bị nhân đôi vì PDF ký
        org.assertj.core.api.Assertions.assertThat(html.split("Lê Văn Zqc", -1).length - 1).isEqualTo(2);
    }

    @Test
    void filtersByAccentInsensitiveQueryAndType() throws Exception {
        mockMvc.perform(as("ROLE_ADMIN", get("/assets/handover-records").param("q", "nguyen van zqa")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("zq-up.pdf")))
                .andExpect(content().string(not(containsString("zq-reclaim.pdf"))));

        mockMvc.perform(as("ROLE_ADMIN", get("/assets/handover-records").param("type", "RECLAIM").param("q", "ZQ-HV-001")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("zq-reclaim.pdf")))
                .andExpect(content().string(not(containsString("zq-up.pdf"))));

        mockMvc.perform(as("ROLE_ADMIN", get("/assets/handover-records").param("status", "DONE").param("q", "zq")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("zq-orig.docx")))
                .andExpect(content().string(not(containsString("zq-up.pdf"))));
    }

    @Test
    void userWithoutAssetsModuleIsRedirected() throws Exception {
        mockMvc.perform(as("ROLE_USER", get("/assets/handover-records")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }
}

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

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** API /assets/handover-records/asset/{id}: biên bản bàn giao / thu hồi của một máy, dedupe yêu cầu ký, chặn người không có module ASSETS. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AssetHandoverRecordPageTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private AssetRepository assetRepository;
    @Autowired private AssetDocumentRepository documentRepository;
    @Autowired private AssetSignRequestRepository signRequestRepository;

    private Long assetId;

    private MockHttpServletRequestBuilder as(String role, MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub-" + role, "name", role, "email", role + "@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority(role)), token, "name")));
    }

    private AssetDocument doc(Long id, String type, String person, String file) {
        AssetDocument d = new AssetDocument();
        d.setAssetId(id);
        d.setDocType(type);
        d.setPersonName(person);
        d.setFilePath(file);
        d.setUploadedAt(LocalDateTime.now());
        return documentRepository.save(d);
    }

    private Long newAsset(String code) {
        Asset a = new Asset();
        a.setAssetType("ZqLaptop");
        a.setInventoryCode(code);
        return assetRepository.save(a).getId();
    }

    @BeforeEach
    void seed() {
        assetId = newAsset("ZQ-HV-001");
        doc(assetId, AssetDocument.TYPE_HANDOVER, "Nguyễn Văn Zqa", "/asset-docs/zq-up.pdf");
        doc(assetId, AssetDocument.TYPE_RECLAIM, "Trần Thị Zqb", "/asset-docs/zq-reclaim.pdf");
        doc(assetId, AssetDocument.TYPE_REPAIR, "Không hiện", "/asset-docs/zq-repair.pdf");

        // Một yêu cầu ký: bản gốc + PDF ký đều là AssetDocument nhưng chỉ ra một dòng
        AssetDocument orig = doc(assetId, AssetDocument.TYPE_HANDOVER, null, "/asset-docs/zq-orig.docx");
        AssetDocument signed = doc(assetId, AssetDocument.TYPE_HANDOVER, null, "/asset-docs/zq-signed.pdf");
        AssetSignRequest sr = new AssetSignRequest();
        sr.setAssetDocumentId(orig.getId());
        sr.setSignedDocumentId(signed.getId());
        sr.setDocType(AssetDocument.TYPE_HANDOVER);
        sr.setSignerName("Lê Văn Zqc");
        sr.setSignerIdentity("zqc@midomax.vn");
        sr.setStatus(AssetSignRequest.STATUS_DONE);
        sr.setCreatedAt(LocalDateTime.now());
        signRequestRepository.save(sr);

        // Biên bản của máy khác không được lẫn vào
        doc(newAsset("ZQ-HV-002"), AssetDocument.TYPE_HANDOVER, "Máy khác", "/asset-docs/zq-other.pdf");
    }

    @Test
    void listsOnlyHandoverAndReclaimOfThisAssetWithoutDuplicatingSignRequest() throws Exception {
        mockMvc.perform(as("ROLE_ADMIN", get("/assets/handover-records/asset/" + assetId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].person", containsInAnyOrder("Nguyễn Văn Zqa", "Trần Thị Zqb", "Lê Văn Zqc")))
                .andExpect(jsonPath("$[?(@.person == 'Lê Văn Zqc')].filePath").value("/asset-docs/zq-orig.docx"))
                .andExpect(jsonPath("$[?(@.person == 'Lê Văn Zqc')].signedPdfReady").value(true))
                .andExpect(jsonPath("$[?(@.person == 'Nguyễn Văn Zqa')].statusCode").value(AssetHandoverRecordService.STATUS_UPLOADED));
    }

    @Test
    void userWithoutAssetsModuleIsRedirected() throws Exception {
        mockMvc.perform(as("ROLE_USER", get("/assets/handover-records/asset/" + assetId)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"));
    }
}

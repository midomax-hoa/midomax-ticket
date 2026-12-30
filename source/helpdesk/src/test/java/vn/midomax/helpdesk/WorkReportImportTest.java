package vn.midomax.helpdesk;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Nhập công việc cũ từ file mẫu Excel: đúng mẫu thì lưu cả cây cha/con, sai 1 dòng thì không lưu gì. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WorkReportImportTest {

    private static final String PROJECT = "ZQ Dự án nhập thử";

    @Autowired private MockMvc mockMvc;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private WorkReportRepository workReportRepository;
    @Autowired private WorkProjectService projects;

    @BeforeEach
    void users() {
        appUserRepository.save(new AppUser("zqnhapdev@midomax.vn", "Dev Nhập", "USER"));
    }

    private MockHttpServletRequestBuilder asUser(MockHttpServletRequestBuilder req) {
        OidcIdToken token = new OidcIdToken("token", Instant.now(), Instant.now().plusSeconds(3600),
                Map.of("sub", "sub", "name", "Nguoi Nhap", "email", "zqnguoinhap@midomax.vn"));
        return req.with(oidcLogin().oidcUser(new DefaultOidcUser(List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), token, "name")));
    }

    /** Lấy chính file mẫu của hệ thống rồi điền các dòng (mỗi dòng 13 cột theo HEADERS). */
    private MockMultipartFile filled(String[]... rows) throws Exception {
        return filledIn(new XSSFWorkbook(new ByteArrayInputStream(WorkReportImportTemplate.build())), rows);
    }

    private MockMultipartFile filledIn(Workbook book, String[]... rows) throws Exception {
        try (Workbook wb = book; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.getSheet(WorkReportImportTemplate.SHEET);
            for (int i = 0; i < rows.length; i++) {
                Row r = s.createRow(i + 1);
                for (int c = 0; c < rows[i].length; c++) if (rows[i][c] != null) r.createCell(c).setCellValue(rows[i][c]);
            }
            wb.write(out);
            return new MockMultipartFile("file", "cong-viec.xlsx", "application/octet-stream", out.toByteArray());
        }
    }

    private List<WorkReport> imported() {
        return workReportRepository.findAll().stream().filter(r -> PROJECT.equals(r.getProjectName())).toList();
    }

    @Test
    void taiFileMauDuocVaDungTieuDe() throws Exception {
        byte[] body = mockMvc.perform(asUser(get("/work-reports/import-template")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(body))) {
            assertThat(wb.getSheet(WorkReportImportTemplate.SHEET).getRow(0).getCell(1).getStringCellValue())
                    .isEqualTo("Dự án\n(BẮT BUỘC với việc cha)");
            assertThat(wb.getSheet("Huong dan")).isNotNull();
        }
    }

    @Test
    void nhapDungMauLuuCaViecChaVaViecCon() throws Exception {
        MockMultipartFile f = filled(
                new String[]{"Việc cha", PROJECT, "Làm lại trang chủ", "", "", "zqnhapdev", "Hoàn thành", "", "01/03/2025", "30/06/2025", "20/06/2025", "Cao", "Xong đợt 1"},
                new String[]{"Việc con", "", "Thiết kế banner", "làm lại TRANG CHỦ", "zqnhapdev@midomax.vn", "", "Hoàn thành", "", "", "", "", "", ""},
                new String[]{"việc con", PROJECT, "Viết nội dung", "Làm lại trang chủ", "", "", "Đang làm", "40", "", "", "", "", ""});
        mockMvc.perform(asUser(multipart("/work-reports/import").file(f)).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("successMessage", "Đã nhập 1 việc cha và 2 việc con từ file."));

        List<WorkReport> all = imported();
        assertThat(all).hasSize(3);
        WorkReport parent = all.stream().filter(r -> r.getParentId() == null).findFirst().orElseThrow();
        assertThat(parent.getCreatedBy()).isEqualTo("zqnguoinhap");
        assertThat(parent.getAssignee()).isEqualTo("zqnguoinhap");
        assertThat(parent.getWatchers()).isEqualTo("zqnhapdev");
        assertThat(parent.getPriority()).isEqualTo("HIGH");
        assertThat(parent.getStartDate().toLocalDate()).isEqualTo(LocalDate.of(2025, 3, 1));
        // Còn 1 việc con đang làm → việc cha tự tính lại, không còn 100%
        assertThat(parent.getProgressPercentage()).isEqualTo(70);
        WorkReport banner = all.stream().filter(r -> "Thiết kế banner".equals(r.getTaskTitle())).findFirst().orElseThrow();
        assertThat(banner.getParentId()).isEqualTo(parent.getId());
        assertThat(banner.getAssignee()).isEqualTo("zqnhapdev");
        assertThat(banner.getStatus()).isEqualTo("COMPLETED");
    }

    @Test
    void coDongSaiThiKhongLuuDongNaoVaBaoDungDong() throws Exception {
        MockMultipartFile f = filled(
                new String[]{"Việc cha", PROJECT, "Việc đúng", "", "", "", "Kế hoạch", "", "", "", "", "", ""},
                new String[]{"Việc cha", "", "Thiếu dự án", "", "", "", "", "", "", "", "", "", ""},
                new String[]{"Việc cha", PROJECT, "Sai người", "", "khongcoai", "", "Đang làm", "150", "32/13/2025", "", "", "Gấp lắm", ""},
                new String[]{"Việc con", PROJECT, "Con mồ côi", "Việc không tồn tại", "", "", "", "", "", "", "", "", ""});
        mockMvc.perform(asUser(multipart("/work-reports/import").file(f)).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("importErrorCount", 3))
                .andExpect(result -> {
                    @SuppressWarnings("unchecked")
                    List<String> errs = (List<String>) result.getFlashMap().get("importErrors");
                    assertThat(errs.get(0)).startsWith("Dòng 3:").contains("thiếu Dự án");
                    assertThat(errs.get(1)).startsWith("Dòng 4:").contains("Tiến độ").contains("Ngày bắt đầu").contains("Ưu tiên");
                    assertThat(errs.get(2)).startsWith("Dòng 5:").contains("không thấy việc cha");
                });
        assertThat(imported()).isEmpty();
    }

    /** Kéo sẵn cột Loại việc xuống các dòng chưa điền thì các dòng đó coi là trống; ô quá 255 ký tự báo theo dòng. */
    @Test
    void dongChiCoLoaiViecBoQuaVaOQuaDaiBaoTheoDong() throws Exception {
        mockMvc.perform(asUser(multipart("/work-reports/import").file(filled(
                        new String[]{"Việc cha", PROJECT, "Chỉ một việc", "", "", "", "", "", "", "", "", "", ""},
                        new String[]{"Việc cha"}, new String[]{"Việc con"}))).with(csrf()))
                .andExpect(flash().attribute("successMessage", "Đã nhập 1 việc cha và 0 việc con từ file."));

        List<String> errs = errorsOf(filled(
                new String[]{"Việc cha", PROJECT, "x".repeat(256), "", "", "", "", "", "", "", "", "", ""}));
        assertThat(errs).hasSize(1);
        assertThat(errs.get(0)).startsWith("Dòng 2:").contains("Tên công việc dài quá 255 ký tự");
    }

    @SuppressWarnings("unchecked")
    private List<String> errorsOf(MockMultipartFile f) throws Exception {
        return (List<String>) mockMvc.perform(asUser(multipart("/work-reports/import").file(f)).with(csrf()))
                .andReturn().getFlashMap().get("importErrors");
    }

    @Test
    void loaiViecPhaiKhopVoiOThuocViecCha() throws Exception {
        List<String> errs = errorsOf(filled(
                new String[]{"Việc cha", PROJECT, "Cha A"},
                new String[]{"", PROJECT, "Quên loại"},
                new String[]{"Việc con", PROJECT, "Quên chọn cha"},
                new String[]{"Việc cha", PROJECT, "Cha mà có cha", "Cha A"},
                new String[]{"Việc cháu", PROJECT, "Loại lạ"}));
        assertThat(errs).hasSize(4);
        assertThat(errs.get(0)).startsWith("Dòng 3:").contains("thiếu Loại việc");
        assertThat(errs.get(1)).startsWith("Dòng 4:").contains("phải chọn Thuộc việc cha");
        assertThat(errs.get(2)).startsWith("Dòng 5:").contains("để trống cột Thuộc việc cha");
        assertThat(errs.get(3)).startsWith("Dòng 6:").contains("không hợp lệ");
        assertThat(imported()).isEmpty();
    }

    @Test
    void viecConTrongDuAnMaTenChaTrungThiBaoDienDuAn() throws Exception {
        List<String> errs = errorsOf(filled(
                new String[]{"Việc cha", PROJECT, "Trùng"},
                new String[]{"Việc cha", "ZQ Khác", "Trùng"},
                new String[]{"Việc con", "", "Con", "Trùng"}));
        assertThat(errs).singleElement().asString().startsWith("Dòng 4:").contains("điền thêm Dự án");
    }

    @Test
    void fileMauCuVanNhapDuoc() throws Exception {
        Workbook old = new XSSFWorkbook();
        Row h = old.createSheet(WorkReportImportTemplate.SHEET).createRow(0);
        for (int i = 0; i < WorkReportImportTemplate.OLD_HEADERS.size(); i++) h.createCell(i).setCellValue(WorkReportImportTemplate.OLD_HEADERS.get(i));
        mockMvc.perform(asUser(multipart("/work-reports/import").file(filledIn(old,
                        new String[]{PROJECT, "Cha", "", "", "", "", "", "", "", "", "Cao", "ghi chú"},
                        new String[]{PROJECT, "Con", "Cha"}))).with(csrf()))
                .andExpect(flash().attribute("successMessage", "Đã nhập 1 việc cha và 1 việc con từ file."));
        assertThat(imported()).filteredOn(r -> r.getParentId() == null).singleElement()
                .extracting(WorkReport::getPriority, WorkReport::getDailyReport).containsExactly("HIGH", "ghi chú");
    }

    /** Công thức sheet ẩn gom đúng tên các việc cha để làm danh sách chọn. */
    @Test
    void danhSachChonViecChaLayTuCacDongViecCha() throws Exception {
        MockMultipartFile f = filled(
                new String[]{"Việc cha", PROJECT, "Cha 1"}, new String[]{"Việc con", "", "Con", "Cha 1"},
                new String[]{"Việc cha", PROJECT, "Cha 2"});
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(f.getBytes()))) {
            var eval = wb.getCreationHelper().createFormulaEvaluator();
            Sheet p = wb.getSheet(WorkReportImportTemplate.PARENT_LIST_SHEET);
            assertThat(eval.evaluate(p.getRow(1).getCell(1)).getStringValue()).isEqualTo("Cha 1");
            assertThat(eval.evaluate(p.getRow(2).getCell(1)).getStringValue()).isEqualTo("Cha 2");
            assertThat(eval.evaluate(p.getRow(3).getCell(1)).getStringValue()).isEmpty();
            assertThat(eval.evaluate(p.getRow(3).getCell(0)).getNumberValue()).isEqualTo(2);
        }
    }

    @Test
    void fileKhongDungMauBiTuChoi() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (Workbook wb = new XSSFWorkbook()) {
            wb.createSheet("Sheet1").createRow(0).createCell(0).setCellValue("Tên");
            wb.write(out);
        }
        MockMultipartFile f = new MockMultipartFile("file", "tu-lam.xlsx", "application/octet-stream", out.toByteArray());
        mockMvc.perform(asUser(multipart("/work-reports/import").file(f)).with(csrf()))
                .andExpect(flash().attribute("importErrorCount", 1));
        assertThat(imported()).isEmpty();
    }

    @Test
    void nhapVaoDuAnMinhKhongThamGiaThiBaoAiSeThay() throws Exception {
        projects.create(PROJECT, WorkProjectService.Charter.EMPTY, "zqnhapdev", false);
        mockMvc.perform(asUser(multipart("/work-reports/import").file(filled(
                        new String[]{"Việc cha", PROJECT, "ZQ một", "", "", "", "Đang làm", "", "", "", "", "", ""},
                        new String[]{"Việc cha", PROJECT, "ZQ hai", "", "", "", "Đang làm", "", "", "", "", "", ""}))).with(csrf()))
                .andExpect(flash().attribute("successMessage", "Đã nhập 2 việc cha và 0 việc con từ file."
                        + " Việc thuộc dự án \"" + PROJECT + "\" nên thành viên dự án đó sẽ thấy việc này."));
    }
}

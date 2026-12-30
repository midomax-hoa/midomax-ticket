package vn.midomax.helpdesk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Luật lập / sửa dự án: chống tự nâng quyền qua tên dự án, luôn còn PO, đổi tên kéo theo công việc. */
@SpringBootTest
@Transactional
class WorkProjectServiceTest {

    private static final WorkProjectService.Charter EMPTY = WorkProjectService.Charter.EMPTY;

    @Autowired private WorkProjectService service;
    @Autowired private WorkProjectAccess access;
    @Autowired private WorkReportRepository reports;
    @Autowired private AppUserRepository users;

    private WorkReport task(String project, String createdBy, Long parentId) {
        WorkReport r = new WorkReport();
        r.setTaskTitle("Zqp việc");
        r.setProjectName(project);
        r.setAssignee(createdBy);
        r.setCreatedBy(createdBy);
        r.setParentId(parentId);
        return reports.saveAndFlush(r);
    }

    private void user(String handle) {
        users.save(new AppUser(handle + "@midomax.vn", "Zqp " + handle, "ROLE_USER"));
    }

    private String projectOf(WorkReport r) {
        return reports.findById(r.getId()).orElseThrow().getProjectName();
    }

    @Test
    void creatorBecomesPo() {
        WorkProject p = service.create("  Zqp Kho hàng ", EMPTY, "zqpan", false);
        assertThat(p.getName()).isEqualTo("Zqp Kho hàng");
        assertThat(service.roleOf(p.getId(), "ZQPAN@midomax.vn")).isEqualTo(WorkProjectRole.PO);
        assertThat(service.projectsOf("zqpan")).extracting(WorkProject::getId).containsExactly(p.getId());
        assertThat(access.scopeOf("zqpan").canManage(" ZQP KHO HÀNG ")).isTrue();
        assertThat(access.scopeOf("zqpbinh").isEmpty()).isTrue();
    }

    @Test
    void cannotClaimNameHoldingTasksOfOthers() {
        task("Zqp Bí mật", "zqpbinh", null);
        String decomposed = Normalizer.normalize("Zqp Bí mật", Normalizer.Form.NFD);
        for (String name : new String[]{"Zqp Bí mật", "  zqp bí MẬT ", decomposed}) {
            assertThatThrownBy(() -> service.create(name, EMPTY, "zqpan", false))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("chỉ Admin");
        }
        assertThat(access.scopeOf("zqpan").isEmpty()).isTrue();
        assertThat(service.create("Zqp Bí mật", EMPTY, "zqpadmin", true).getId()).as("Admin lập được").isNotNull();
    }

    /** Collation của DB coi hai tên này là một; luật của app coi là hai — lập tên không dấu không được chạm việc có dấu. */
    @Test
    void accentVariantIsAnotherProjectAndExposesNothing() {
        WorkReport secret = task("Zqp Bán hàng", "zqpbinh", null);
        service.create("Zqp Ban hang", EMPTY, "zqpan", false);
        assertThat(access.scopeOf("zqpan").canManage(secret.getProjectName())).isFalse();
        assertThat(WorkReportVisibility.filter(reports.findAll(), "zqpan", access.scopeOf("zqpan"))).isEmpty();
        assertThatThrownBy(() -> service.create("Zqp Bán hàng", EMPTY, "zqpan", false))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("chỉ Admin");
    }

    @Test
    void ownTasksDoNotBlockButOthersTreeDoes() {
        WorkReport mine = task("Zqp Của mình", "zqpan", null);
        task("Zqp Của mình", "zqpbinh", mine.getId()); // người khác thêm việc con dưới việc của mình: mình vẫn thấy cả cây
        assertThat(service.create("Zqp Của mình", EMPTY, "zqpan", false).getId()).isNotNull();

        WorkReport theirs = task("Zqp Của họ", "zqpbinh", null);
        task("Zqp Lệch", "zqpan", theirs.getId()); // việc con ghi tên lệch, cây là của người khác
        assertThatThrownBy(() -> service.create("Zqp Lệch", EMPTY, "zqpan", false)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void reservedAndInvalidNamesRejectedEvenForAdmin() {
        for (String name : new String[]{null, "  ", "\u00A0", "Dự án chung", " DỰ ÁN  CHUNG ", "Du an chung", "all",
                "Zqp\nxuống dòng", "z".repeat(256)}) {
            assertThatThrownBy(() -> service.create(name, EMPTY, "zqpadmin", true))
                    .as("tên: %s", name).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void duplicateProjectNameRejected() {
        service.create("Zqp Trùng", EMPTY, "zqpan", false);
        assertThatThrownBy(() -> service.create("ZQP trùng", EMPTY, "zqpadmin", true))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Đã có dự án");
    }

    @Test
    void renameMovesTasksAndKeepsScope() {
        WorkReport mine = task("zqp cũ ", "zqpan", null);
        WorkReport accentless = task("Zqp Cu", "zqpbinh", null); // trùng theo collation, khác theo luật app
        WorkProject p = service.create("Zqp Cũ", EMPTY, "zqpan", false);
        assertThat(service.rename(p.getId(), "Zqp Mới", "zqpan", false).getName()).isEqualTo("Zqp Mới");
        assertThat(projectOf(mine)).isEqualTo("Zqp Mới");
        assertThat(projectOf(accentless)).isEqualTo("Zqp Cu");
        assertThat(access.scopeOf("zqpan").canManage("Zqp Mới")).isTrue();
        assertThat(access.scopeOf("zqpan").canManage("Zqp Cũ")).isFalse();
        // Chỉ đổi hoa / thường: vẫn là dự án này
        service.rename(p.getId(), "ZQP MỚI", "zqpan", false);
        assertThat(projectOf(mine)).isEqualTo("ZQP MỚI");
    }

    @Test
    void renameCannotSwallowOtherNames() {
        task("Zqp Đang dùng", "zqpbinh", null);
        service.create("Zqp Dự án khác", EMPTY, "zqpbinh", false);
        WorkProject p = service.create("Zqp Gốc", EMPTY, "zqpan", false);
        for (String name : new String[]{"zqp đang dùng", "Zqp Dự án khác", "Dự án chung"}) {
            assertThatThrownBy(() -> service.rename(p.getId(), name, "zqpan", false)).isInstanceOf(IllegalStateException.class);
            assertThatThrownBy(() -> service.rename(p.getId(), name, "zqpadmin", true)).isInstanceOf(IllegalStateException.class);
        }
        assertThat(service.find(p.getId()).getName()).isEqualTo("Zqp Gốc");
    }

    @Test
    void onlyPoOrAdminConfigures() {
        user("zqpsm");
        WorkProject p = service.create("Zqp Quyền", EMPTY, "zqpan", false);
        service.addMember(p.getId(), "zqpsm@midomax.vn", WorkProjectRole.SCRUM_MASTER, "zqpan", false);
        for (String who : new String[]{"zqpsm", "zqpngoai"}) {
            assertThatThrownBy(() -> service.updateCharter(p.getId(), EMPTY, who, false)).isInstanceOf(ResponseStatusException.class);
            assertThatThrownBy(() -> service.rename(p.getId(), "Zqp X", who, false)).isInstanceOf(ResponseStatusException.class);
            assertThatThrownBy(() -> service.setClosed(p.getId(), true, who, false)).isInstanceOf(ResponseStatusException.class);
            assertThatThrownBy(() -> service.addMember(p.getId(), who, WorkProjectRole.PO, who, false)).isInstanceOf(ResponseStatusException.class);
            assertThatThrownBy(() -> service.changeRole(p.getId(), who, WorkProjectRole.PO, who, false)).isInstanceOf(ResponseStatusException.class);
            assertThatThrownBy(() -> service.removeMember(p.getId(), "zqpan", who, false)).isInstanceOf(ResponseStatusException.class);
        }
        assertThat(service.changeRole(p.getId(), "zqpsm", WorkProjectRole.MEMBER, "zqpadmin", true).getRole())
                .isEqualTo(WorkProjectRole.MEMBER);
    }

    @Test
    void lastPoCannotLeaveOrBeDemoted() {
        user("zqpbinh");
        WorkProject p = service.create("Zqp PO", EMPTY, "zqpan", false);
        assertThatThrownBy(() -> service.removeMember(p.getId(), "zqpan", "zqpan", false)).hasMessageContaining("ít nhất một Product Owner");
        assertThatThrownBy(() -> service.changeRole(p.getId(), "zqpan", WorkProjectRole.MEMBER, "zqpadmin", true))
                .hasMessageContaining("ít nhất một Product Owner");

        service.addMember(p.getId(), "zqpbinh", WorkProjectRole.PO, "zqpan", false);
        service.removeMember(p.getId(), "zqpan", "zqpan", false);
        assertThat(service.members(p.getId())).extracting(WorkProjectMember::getHandle).containsExactly("zqpbinh");
        assertThat(access.scopeOf("zqpan").isEmpty()).as("gỡ ra là mất quyền ngay").isTrue();
    }

    @Test
    void memberMustHaveAccountAndBeUnique() {
        user("zqpbinh");
        WorkProject p = service.create("Zqp Thành viên", EMPTY, "zqpan", false);
        assertThatThrownBy(() -> service.addMember(p.getId(), "zqpkhongco", WorkProjectRole.MEMBER, "zqpan", false))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Không tìm thấy tài khoản");
        assertThatThrownBy(() -> service.addMember(p.getId(), "zqpbinh", null, "zqpan", false)).isInstanceOf(IllegalStateException.class);
        service.addMember(p.getId(), "zqpbinh", WorkProjectRole.MEMBER, "zqpan", false);
        assertThatThrownBy(() -> service.addMember(p.getId(), "ZQPBINH", WorkProjectRole.MEMBER, "zqpan", false))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("đã ở trong dự án");
    }

    @Test
    void closedProjectStaysVisibleButConfigIsLocked() {
        WorkProject p = service.create("Zqp Đóng", EMPTY, "zqpan", false);
        service.setClosed(p.getId(), true, "zqpan", false);
        assertThat(access.scopeOf("zqpan").viewNames()).contains(WorkProject.keyOf("Zqp Đóng"));
        assertThatThrownBy(() -> service.updateCharter(p.getId(), EMPTY, "zqpan", false)).hasMessageContaining("đã đóng");
        assertThatThrownBy(() -> service.rename(p.getId(), "Zqp Khác", "zqpadmin", true)).hasMessageContaining("đã đóng");
        service.setClosed(p.getId(), false, "zqpan", false);
        assertThat(service.rename(p.getId(), "Zqp Khác", "zqpan", false).getName()).isEqualTo("Zqp Khác");
    }

    @Test
    void charterIsValidated() {
        LocalDate day = LocalDate.of(2027, 1, 10);
        WorkProject p = service.create("Zqp Điều lệ", new WorkProjectService.Charter(" Mục tiêu ", "", null, null,
                "https://example.com/dieu-le", day, day), "zqpan", false);
        assertThat(p.getGoal()).isEqualTo("Mục tiêu");
        assertThat(p.getScope()).isNull();
        assertThatThrownBy(() -> service.updateCharter(p.getId(), new WorkProjectService.Charter(null, null, null, null,
                "javascript:alert(1)", null, null), "zqpan", false)).hasMessageContaining("http");
        assertThatThrownBy(() -> service.updateCharter(p.getId(), new WorkProjectService.Charter(null, null, null, null,
                null, day, day.minusDays(1)), "zqpan", false)).hasMessageContaining("Ngày kết thúc");
        assertThatThrownBy(() -> service.updateCharter(p.getId(), new WorkProjectService.Charter("x".repeat(10_001), null, null,
                null, null, null, null), "zqpan", false)).hasMessageContaining("tối đa");
    }

    // ===== Xoá tài khoản =====

    private Long accountId(String email) {
        return users.findByEmail(email).orElseThrow().getId();
    }

    @Test
    void deletingAccountDropsMembershipsAndReportsProjectsWithoutPo() {
        for (String h : new String[]{"zqpan", "zqpbinh", "zqpchi"}) user(h);
        Long alone = service.create("Zqp Một PO", EMPTY, "zqpan", false).getId(), shared = service.create("Zqp Hai PO", EMPTY, "zqpan", false).getId();
        service.addMember(alone, "zqpbinh", WorkProjectRole.MEMBER, "zqpan", false);
        service.addMember(shared, "zqpbinh", WorkProjectRole.PO, "zqpan", false);

        assertThat(service.deleteAccount(accountId("zqpan@midomax.vn"))).containsExactly("Zqp Một PO");
        assertThat(users.findByEmail("zqpan@midomax.vn")).isEmpty();
        assertThat(service.projectsOf("zqpan")).isEmpty();
        assertThat(access.scopeOf("zqpan").isEmpty()).isTrue();

        // Dự án không còn PO nào: Admin vẫn sửa được thành viên và đặt PO mới
        service.addMember(alone, "zqpchi", WorkProjectRole.MEMBER, "zqpadmin", true);
        service.changeRole(alone, "zqpchi", WorkProjectRole.SCRUM_MASTER, "zqpadmin", true);
        service.removeMember(alone, "zqpchi", "zqpadmin", true);
        assertThat(service.changeRole(alone, "zqpbinh", WorkProjectRole.PO, "zqpadmin", true).getRole()).isEqualTo(WorkProjectRole.PO);
        service.updateCharter(alone, EMPTY, "zqpbinh", false);
    }

    @Test
    void membershipStaysWhenAnotherAccountHasSameHandle() {
        user("zqpan");
        users.save(new AppUser("zqpan@tenmien-khac.vn", "Zqp An 2", "ROLE_USER"));
        Long p = service.create("Zqp Trùng tài khoản", EMPTY, "zqpan", false).getId();
        assertThat(service.deleteAccount(accountId("zqpan@midomax.vn"))).isEmpty();
        assertThat(service.roleOf(p, "zqpan")).isEqualTo(WorkProjectRole.PO);
    }

    @Test
    void addingManyIsAllOrNothing() {
        user("zqpbinh");
        user("zqpchi");
        Long p = service.create("Zqp Nhiều người", EMPTY, "zqpan", false).getId();
        assertThat(service.addMembers(p, java.util.List.of("zqpbinh", "ZQPCHI@midomax.vn"), WorkProjectRole.MEMBER, "zqpan", false))
                .extracting(WorkProjectMember::getHandle).containsExactly("zqpbinh", "zqpchi");
        assertThatThrownBy(() -> service.addMembers(p, java.util.List.of("zqpkhongco"), WorkProjectRole.MEMBER, "zqpan", false))
                .hasMessageContaining("Không tìm thấy tài khoản");
    }
}

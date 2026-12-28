package vn.midomax.helpdesk;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;

/**
 * Cột tự đặt tên trên Bảng công việc (kiểu Trello). Mỗi cột gắn 1 trạng thái gốc; trạng thái
 * cố định từ lúc tạo để kéo thẻ vào cột luôn ra đúng trạng thái. Luôn giữ ≥ 1 cột cho mỗi trạng thái
 * để việc nào cũng có chỗ hiện.
 * Ô đánh giá ({@link WorkBoardColumn#isReview()}) là cột loại riêng, luôn COMPLETED: việc đã xong kéo vào để nhìn lại
 * ("Tốt", "Cần xem xét"...). Việc mới hoàn thành không bao giờ tự rơi vào ô đánh giá.
 */
@Service
public class WorkBoardColumnService {

    public static final List<String> STATUSES = List.of("PLANNING", "PROGRESS", "COMPLETED");
    /** Bảng dùng chung cả nhóm: chặn tạo cột vô hạn. */
    static final int MAX_COLUMNS = 30;

    private final WorkBoardColumnRepository columnRepository;
    private final WorkReportRepository reportRepository;

    public WorkBoardColumnService(WorkBoardColumnRepository columnRepository, WorkReportRepository reportRepository) {
        this.columnRepository = columnRepository;
        this.reportRepository = reportRepository;
    }

    public List<WorkBoardColumn> list() {
        return columnRepository.findAllByOrderByPositionAscIdAsc();
    }

    @Transactional
    public WorkBoardColumn create(String name, String status, boolean review, String user) {
        String st = review ? "COMPLETED" : status == null ? "" : status.trim().toUpperCase();
        if (!STATUSES.contains(st)) throw bad("Trạng thái cột không hợp lệ.");
        List<WorkBoardColumn> existing = list();
        if (existing.size() >= MAX_COLUMNS) throw bad("Bảng đã đủ " + MAX_COLUMNS + " cột, hãy xoá bớt cột không dùng.");
        WorkBoardColumn c = new WorkBoardColumn();
        c.setName(cleanName(name));
        c.setStatus(st);
        c.setReview(review);
        c.setPosition(existing.stream().mapToInt(WorkBoardColumn::getPosition).max().orElse(-1) + 1);
        c.setCreatedBy(user);
        return columnRepository.save(c);
    }

    /**
     * Tên ô đánh giá chính là nhãn đánh giá của mọi việc trong ô → chỉ người tạo ô hoặc Admin hệ thống được đổi tên / xoá ô.
     * Ô đã chứa đánh giá của việc do NGƯỜI KHÁC tạo thì chỉ còn Admin: ai cũng tạo được ô, nên nếu không chặn thì
     * người tạo ô đổi "Tốt" thành "Kém" hay xoá ô là sửa / xoá đánh giá của người khác.
     */
    private void assertReviewBoxOwner(WorkBoardColumn c, String user, boolean admin) {
        if (!c.isReview() || admin) return;
        if (c.getCreatedBy() == null || !c.getCreatedBy().equalsIgnoreCase(user)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ người tạo ô đánh giá hoặc Admin mới đổi tên / xoá được ô này.");
        }
        if (reportRepository.countInColumnNotCreatedBy(c.getId(), user == null ? "" : user.trim().toLowerCase()) > 0) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Ô này đang chứa đánh giá cho việc do người khác tạo nên chỉ Admin mới đổi tên / xoá được.");
        }
    }

    @Transactional
    public WorkBoardColumn rename(Long id, String name, String user, boolean admin) {
        WorkBoardColumn c = find(id);
        assertReviewBoxOwner(c, user, admin);
        c.setName(cleanName(name));
        return columnRepository.save(c);
    }

    /** Xoá cột; thẻ trong cột tự về cột đầu tiên cùng trạng thái. Chỉ admin/quản lý hoặc người tạo cột. */
    @Transactional
    public void delete(Long id, String user, boolean manager, boolean admin) {
        WorkBoardColumn c = find(id);
        assertReviewBoxOwner(c, user, admin);
        if (!manager && (c.getCreatedBy() == null || !c.getCreatedBy().equalsIgnoreCase(user))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ người tạo cột hoặc quản lý mới xoá được cột này.");
        }
        // Ô đánh giá xoá tự do (việc trong ô về cột Hoàn thành); cột làm việc phải còn ít nhất 1 cho mỗi trạng thái
        if (!c.isReview() && columnRepository.countByStatusAndReviewFalse(c.getStatus()) <= 1) {
            throw bad("Phải giữ ít nhất một cột cho trạng thái này.");
        }
        reportRepository.detachFromBoardColumn(id);
        columnRepository.delete(c);
    }

    /** Sắp lại thứ tự cột theo danh sách id gửi lên; id lạ bị bỏ qua, cột không có trong danh sách xếp cuối. */
    @Transactional
    public void reorder(List<Long> ids) {
        Map<Long, WorkBoardColumn> byId = new LinkedHashMap<>();
        list().forEach(c -> byId.put(c.getId(), c));
        int pos = 0;
        for (Long id : ids) {
            WorkBoardColumn c = byId.remove(id);
            if (c != null) c.setPosition(pos++);
        }
        for (WorkBoardColumn rest : byId.values()) rest.setPosition(pos++);
        columnRepository.saveAll(list());
    }

    /** Đặt các thẻ (đã kiểm quyền ở controller) vào cột theo đúng thứ tự gửi lên. */
    @Transactional
    public void placeCards(Long columnId, List<Long> orderedReportIds) {
        find(columnId);
        int pos = 0;
        for (Long id : orderedReportIds) reportRepository.placeOnBoard(id, columnId, pos++);
    }

    /** id ô đánh giá → tên ô. Tên ô chính là nhãn đánh giá của các việc đang nằm trong ô. */
    public Map<Long, String> reviewLabels() {
        Map<Long, String> labels = new LinkedHashMap<>(); // không dùng Map.of: template gọi get(null) với việc chưa xếp cột
        list().stream().filter(WorkBoardColumn::isReview).forEach(c -> labels.put(c.getId(), c.getName()));
        return labels;
    }

    /** Nhãn đánh giá của một việc: tên ô đánh giá nó đang nằm; null nếu chưa đánh giá hoặc việc không còn Hoàn thành. */
    public static String reviewLabelOf(WorkReport r, Map<Long, String> reviewLabels) {
        return r != null && r.getBoardColumnId() != null && r.getStatus() != null
                && "COMPLETED".equalsIgnoreCase(r.getStatus().trim()) ? reviewLabels.get(r.getBoardColumnId()) : null;
    }

    public WorkBoardColumn find(Long id) {
        return columnRepository.findById(id == null ? -1L : id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cột."));
    }

    private static String cleanName(String name) {
        String n = name == null ? "" : name.trim().replaceAll("\\s+", " ");
        if (n.isEmpty()) throw bad("Tên cột không được để trống.");
        if (n.length() > 80) throw bad("Tên cột tối đa 80 ký tự.");
        return n;
    }

    private static ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }
}

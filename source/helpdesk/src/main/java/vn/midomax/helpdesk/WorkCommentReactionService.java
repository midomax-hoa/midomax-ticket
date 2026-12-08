package vn.midomax.helpdesk;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Thả cảm xúc cho bình luận công việc như mạng xã hội: bấm lần 1 là thả, bấm lần 2 là gỡ.
 * Chỉ 2 loại LIKE (👍) và HEART (❤). Quyền xem công việc do controller kiểm tra trước khi gọi.
 */
@Service
public class WorkCommentReactionService {

    public static final List<String> TYPES = List.of("LIKE", "HEART");

    private final WorkCommentReactionRepository reactionRepository;
    private final WorkCommentRepository commentRepository;

    public WorkCommentReactionService(WorkCommentReactionRepository reactionRepository, WorkCommentRepository commentRepository) {
        this.reactionRepository = reactionRepository;
        this.commentRepository = commentRepository;
    }

    /** Công việc chứa bình luận (để controller kiểm tra quyền), null nếu bình luận không tồn tại. */
    public Long reportIdOf(Long commentId) {
        return commentId == null ? null : commentRepository.findById(commentId).map(WorkComment::getWorkReportId).orElse(null);
    }

    /** Bật / tắt cảm xúc của {@code user} trên bình luận, trả lại tóm tắt mới của bình luận đó. */
    @Transactional
    public Map<String, Object> toggle(Long commentId, String user, String type) {
        String t = type == null ? "" : type.trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(t)) throw new IllegalArgumentException("Loại cảm xúc không hợp lệ: " + type);
        if (user == null || user.isBlank()) throw new IllegalArgumentException("Chưa đăng nhập");
        reactionRepository.findByCommentIdAndUsernameAndReaction(commentId, user, t)
                .ifPresentOrElse(reactionRepository::delete,
                        () -> reactionRepository.save(new WorkCommentReaction(commentId, user, t)));
        reactionRepository.flush();
        return summarize(List.of(commentId), user).getOrDefault(commentId, empty());
    }

    /**
     * Tóm tắt cảm xúc theo từng bình luận: {LIKE: {count, by:[...]}, HEART: {...}, mine:[loại tôi đã thả]}.
     * Bình luận chưa có cảm xúc nào thì không có khoá trong map.
     */
    public Map<Long, Map<String, Object>> summarize(Collection<Long> commentIds, String me) {
        Map<Long, Map<String, Object>> out = new HashMap<>();
        if (commentIds == null || commentIds.isEmpty()) return out;
        for (WorkCommentReaction r : reactionRepository.findByCommentIdInOrderByCreatedAtAsc(commentIds)) {
            Map<String, Object> s = out.computeIfAbsent(r.getCommentId(), k -> empty());
            @SuppressWarnings("unchecked")
            Map<String, Object> bucket = (Map<String, Object>) s.get(r.getReaction());
            if (bucket == null) continue; // loại cũ không còn hỗ trợ
            @SuppressWarnings("unchecked")
            List<String> by = (List<String>) bucket.get("by");
            by.add(r.getUsername());
            bucket.put("count", by.size());
            if (me != null && me.equalsIgnoreCase(r.getUsername())) {
                @SuppressWarnings("unchecked")
                List<String> mine = (List<String>) s.get("mine");
                mine.add(r.getReaction());
            }
        }
        return out;
    }

    private static Map<String, Object> empty() {
        Map<String, Object> s = new HashMap<>();
        for (String t : TYPES) {
            Map<String, Object> bucket = new HashMap<>();
            bucket.put("count", 0);
            bucket.put("by", new ArrayList<String>());
            s.put(t, bucket);
        }
        s.put("mine", new ArrayList<String>());
        return s;
    }
}

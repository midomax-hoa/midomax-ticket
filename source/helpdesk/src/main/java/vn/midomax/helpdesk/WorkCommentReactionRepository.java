package vn.midomax.helpdesk;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WorkCommentReactionRepository extends JpaRepository<WorkCommentReaction, Long> {
    List<WorkCommentReaction> findByCommentIdInOrderByCreatedAtAsc(Collection<Long> commentIds);
    Optional<WorkCommentReaction> findByCommentIdAndUsernameAndReaction(Long commentId, String username, String reaction);
}

package com.socialapp.post;

import com.socialapp.user.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PostCommentLikeRepository extends JpaRepository<PostCommentLike, Long> {
    Optional<PostCommentLike> findByCommentAndUser(PostComment comment, UserAccount user);

    List<PostCommentLike> findByComment_IdInAndUser(Collection<Long> commentIds, UserAccount user);

    @Query("""
            select commentLike.comment.id as commentId, count(commentLike.id) as likeCount
            from PostCommentLike commentLike
            where commentLike.comment.id in :commentIds
            group by commentLike.comment.id
            """)
    List<PostCommentLikeCount> countByCommentIds(@Param("commentIds") Collection<Long> commentIds);

    long deleteByComment_IdIn(Collection<Long> commentIds);

    long deleteByUser(UserAccount user);
}

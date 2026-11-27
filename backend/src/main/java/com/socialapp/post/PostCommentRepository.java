package com.socialapp.post;

import com.socialapp.user.UserAccount;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PostCommentRepository extends JpaRepository<PostComment, Long> {
    Optional<PostComment> findByIdAndPost_Id(Long id, Long postId);

    List<PostComment> findByPost_IdIn(Collection<Long> postIds);

    List<PostComment> findByPost_IdOrderByIdDesc(Long postId, Pageable pageable);

    List<PostComment> findByPost_IdAndIdLessThanOrderByIdDesc(
            Long postId, Long beforeCommentId, Pageable pageable);

    @Query("""
            select commentEntry.post.id as postId, count(commentEntry.id) as commentCount
            from PostComment commentEntry
            where commentEntry.post.id in :postIds
            group by commentEntry.post.id
            """)
    List<PostCommentCount> countByPostIds(@Param("postIds") Collection<Long> postIds);

    long deleteByPost_IdIn(Collection<Long> postIds);

    List<PostComment> findByAuthor(UserAccount author);

    long deleteByAuthor(UserAccount author);
}

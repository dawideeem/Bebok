package com.socialapp.post;

import com.socialapp.user.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PostLikeRepository extends JpaRepository<PostLike, Long> {
    Optional<PostLike> findByPostAndUser(Post post, UserAccount user);

    List<PostLike> findByPost_IdInAndUser(Collection<Long> postIds, UserAccount user);

    List<PostLike> findByPost_IdOrderByCreatedAtAsc(Long postId);

    @Query("""
            select postLike.post.id as postId, count(postLike.id) as likeCount
            from PostLike postLike
            where postLike.post.id in :postIds
            group by postLike.post.id
            """)
    List<PostLikeCount> countByPostIds(@Param("postIds") Collection<Long> postIds);

    long deleteByPost_IdIn(Collection<Long> postIds);

    long deleteByUser(UserAccount user);
}

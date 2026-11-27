package com.socialapp.post;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface PostRepository extends JpaRepository<Post, Long> {
    List<Post> findTop50ByAuthor_IdInOrderByCreatedAtDesc(Collection<Long> authorIds);
    List<Post> findByAuthor_IdOrderByCreatedAtDesc(Long authorId);
    List<Post> findAllByOrderByCreatedAtDesc();

    @Query("""
            SELECT post FROM Post post
            WHERE post.author.id IN :authorIds
              AND (
                :search = '' OR
                LOWER(post.content) LIKE CONCAT('%', LOWER(:search), '%') OR
                LOWER(post.author.username) LIKE CONCAT('%', LOWER(:search), '%') OR
                LOWER(post.author.displayName) LIKE CONCAT('%', LOWER(:search), '%')
              )
              AND (
                :hasCursor = false OR
                post.createdAt < :beforeCreatedAt OR
                (post.createdAt = :beforeCreatedAt AND post.id < :beforeId)
              )
            ORDER BY post.createdAt DESC, post.id DESC
            """)
    List<Post> findFeedPage(
            @Param("authorIds") Collection<Long> authorIds,
            @Param("search") String search,
            @Param("hasCursor") boolean hasCursor,
            @Param("beforeCreatedAt") Instant beforeCreatedAt,
            @Param("beforeId") Long beforeId,
            Pageable pageable);
}

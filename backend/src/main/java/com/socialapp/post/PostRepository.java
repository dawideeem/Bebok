package com.socialapp.post;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface PostRepository extends JpaRepository<Post, Long> {
    List<Post> findTop50ByAuthor_IdInOrderByCreatedAtDesc(Collection<Long> authorIds);
    List<Post> findByAuthor_IdOrderByCreatedAtDesc(Long authorId);
    List<Post> findAllByOrderByCreatedAtDesc();
}

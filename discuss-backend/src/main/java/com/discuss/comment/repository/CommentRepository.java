package com.discuss.comment.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import com.discuss.comment.model.Comment;

public interface CommentRepository extends MongoRepository<Comment, String> {

    Page<Comment> findByPostIdAndParentCommentIdIsNull(
            String postId,
            Pageable pageable
    );

    Page<Comment> findByPostIdAndParentCommentId(
            String postId,
            String parentCommentId,
            Pageable pageable
    );

    void deleteByPostId(String postId);
}
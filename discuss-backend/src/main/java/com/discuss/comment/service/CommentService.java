package com.discuss.comment.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import com.discuss.comment.dto.CommentPageResponse;
import com.discuss.comment.dto.CommentResponse;
import com.discuss.comment.dto.CreateCommentRequest;
import com.discuss.comment.dto.UpdateCommentRequest;
import com.discuss.comment.exception.CommentEditExpiredException;
import com.discuss.comment.exception.CommentNotFoundException;
import com.discuss.comment.exception.CommentOwnershipException;
import com.discuss.comment.model.Comment;
import com.discuss.comment.repository.CommentRepository;
import com.discuss.post.model.Post;
import com.discuss.post.repository.PostRepository;

@Service
public class CommentService {

    private final CommentRepository commentRepository;
    private final PostRepository postRepository;
    private final MongoTemplate mongoTemplate;

    public CommentService(
            CommentRepository commentRepository,
            PostRepository postRepository,
            MongoTemplate mongoTemplate) {

        this.commentRepository = commentRepository;
        this.postRepository = postRepository;
        this.mongoTemplate = mongoTemplate;
    }

    // CREATE COMMENT OR REPLY
    public CommentResponse createComment(
            String postId,
            String authorId,
            CreateCommentRequest request) {

        if (!postRepository.existsById(postId)) {
            throw new IllegalArgumentException("Post not found");
        }

        String parentCommentId = normalizeOptional(
                request.getParentCommentId()
        );

        if (parentCommentId != null) {
            Comment parentComment = findComment(parentCommentId);

            if (!parentComment.getPostId().equals(postId)) {
                throw new IllegalArgumentException(
                        "Parent comment does not belong to this post"
                );
            }
        }

        Comment comment = new Comment();

        comment.setPostId(postId);
        comment.setAuthorId(authorId);
        comment.setParentCommentId(parentCommentId);
        comment.setContent(request.getContent().trim());
        comment.setScore(0);
        comment.setDeleted(false);

        Instant now = Instant.now();

        comment.setCreatedAt(now);
        comment.setUpdatedAt(now);

        Comment savedComment = commentRepository.save(comment);

        updatePostCommentCount(postId, 1);

        return mapToResponse(savedComment);
    }

    public CommentPageResponse getComments(
            String postId,
            int page,
            int size,
            String sort) {

        if (!postRepository.existsById(postId)) {
            throw new IllegalArgumentException("Post not found");
        }

        Pageable pageable = createPageable(page, size, sort);

        Page<Comment> commentPage
                = commentRepository.findByPostIdAndParentCommentIdIsNull(
                        postId,
                        pageable
                );

        return mapToPageResponse(commentPage);
    }

    public CommentPageResponse getReplies(
            String commentId,
            int page,
            int size,
            String sort) {

        Comment parentComment = findComment(commentId);

        Pageable pageable = createPageable(page, size, sort);

        Page<Comment> replyPage
                = commentRepository.findByPostIdAndParentCommentId(
                        parentComment.getPostId(),
                        commentId,
                        pageable
                );

        return mapToPageResponse(replyPage);
    }

    public CommentResponse updateComment(
            String commentId,
            String userId,
            UpdateCommentRequest request) {

        Comment comment = findComment(commentId);

        verifyOwnership(comment, userId);

        if (comment.isDeleted()) {
            throw new IllegalArgumentException(
                    "Deleted comments cannot be edited"
            );
        }

        Instant editDeadline = comment.getCreatedAt()
                .plus(Duration.ofMinutes(10));

        if (Instant.now().isAfter(editDeadline)) {
            throw new CommentEditExpiredException(
                    "Comments can only be edited within 10 minutes of creation"
            );
        }

        comment.setContent(request.getContent().trim());
        comment.setUpdatedAt(Instant.now());

        Comment updatedComment = commentRepository.save(comment);

        return mapToResponse(updatedComment);
    }

    public void deleteComment(String commentId, String userId) {

        Comment comment = findComment(commentId);

        verifyOwnership(comment, userId);

        if (comment.isDeleted()) {
            return;
        }

        comment.setDeleted(true);
        comment.setContent("This comment has been deleted.");
        comment.setUpdatedAt(Instant.now());

        commentRepository.save(comment);
    }

    public void deleteCommentsByPostId(String postId) {
        commentRepository.deleteByPostId(postId);
    }

    private Comment findComment(String commentId) {

        return commentRepository.findById(commentId)
                .orElseThrow(()
                        -> new CommentNotFoundException("Comment not found")
                );
    }

    private void verifyOwnership(Comment comment, String userId) {

        if (!comment.getAuthorId().equals(userId)) {
            throw new CommentOwnershipException(
                    "You are not allowed to modify this comment"
            );
        }
    }

    private void updatePostCommentCount(String postId, int increment) {

        Query query = Query.query(
                Criteria.where("_id").is(postId)
        );

        Update update = new Update()
                .inc("commentCount", increment);

        mongoTemplate.updateFirst(query, update, Post.class);
    }

    private Pageable createPageable(
            int page,
            int size,
            String sort) {

        if (page < 0) {
            throw new IllegalArgumentException(
                    "Page cannot be negative"
            );
        }

        if (size < 1 || size > 100) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and 100"
            );
        }

        if (sort == null || sort.isBlank()) {
            sort = "oldest";
        }

        Sort sorting = switch (sort.toLowerCase(Locale.ROOT)) {

            case "oldest" ->
                Sort.by(
                Sort.Order.asc("createdAt"),
                Sort.Order.asc("id")
                );

            case "newest" ->
                Sort.by(
                Sort.Order.desc("createdAt"),
                Sort.Order.asc("id")
                );

            default ->
                throw new IllegalArgumentException(
                        "Unsupported sort option. Use 'oldest' or 'newest'."
                );
        };

        return PageRequest.of(page, size, sorting);
    }

    private CommentPageResponse mapToPageResponse(
            Page<Comment> commentPage) {

        List<CommentResponse> comments = commentPage.getContent()
                .stream()
                .map(this::mapToResponse)
                .toList();

        return new CommentPageResponse(
                comments,
                commentPage.getNumber(),
                commentPage.getSize(),
                commentPage.getTotalElements(),
                commentPage.getTotalPages(),
                commentPage.isLast()
        );
    }

private CommentResponse mapToResponse(Comment comment) {

    CommentResponse response = new CommentResponse();

    response.setId(comment.getId());
    response.setPostId(comment.getPostId());

    if (comment.isDeleted()) {
        response.setAuthorId(null);
        response.setAuthorName("Unknown user");
    } else {
        response.setAuthorId(comment.getAuthorId());
        response.setAuthorName(null);
    }

    response.setParentCommentId(comment.getParentCommentId());
    response.setContent(comment.getContent());
    response.setScore(comment.getScore());
    response.setDeleted(comment.isDeleted());
    response.setCreatedAt(comment.getCreatedAt());
    response.setUpdatedAt(comment.getUpdatedAt());

    return response;
}

    private String normalizeOptional(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }
}

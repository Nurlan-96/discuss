package com.discuss.comment.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.discuss.auth.security.CustomUserPrincipal;
import com.discuss.comment.dto.CommentPageResponse;
import com.discuss.comment.dto.CommentResponse;
import com.discuss.comment.dto.CreateCommentRequest;
import com.discuss.comment.dto.UpdateCommentRequest;
import com.discuss.comment.service.CommentService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    // CREATE COMMENT OR REPLY
    @PostMapping("/posts/{postId}/comments")
    public ResponseEntity<CommentResponse> createComment(
            @PathVariable String postId,
            Authentication authentication,
            @Valid @RequestBody CreateCommentRequest request) {

        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();

        CommentResponse response = commentService.createComment(
                postId,
                principal.getId(),
                request
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // GET TOP-LEVEL COMMENTS
    @GetMapping("/posts/{postId}/comments")
    public ResponseEntity<CommentPageResponse> getComments(
            @PathVariable String postId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "oldest") String sort) {

        return ResponseEntity.ok(
                commentService.getComments(postId, page, size, sort)
        );
    }

    // GET REPLIES
    @GetMapping("/comments/{commentId}/replies")
    public ResponseEntity<CommentPageResponse> getReplies(
            @PathVariable String commentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "oldest") String sort) {

        return ResponseEntity.ok(
                commentService.getReplies(commentId, page, size, sort)
        );
    }

    // UPDATE COMMENT
    @PatchMapping("/comments/{commentId}")
    public ResponseEntity<CommentResponse> updateComment(
            @PathVariable String commentId,
            Authentication authentication,
            @Valid @RequestBody UpdateCommentRequest request) {

        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();

        CommentResponse response = commentService.updateComment(
                commentId,
                principal.getId(),
                request
        );

        return ResponseEntity.ok(response);
    }

    // DELETE COMMENT
    @DeleteMapping("/comments/{commentId}")
    public ResponseEntity<Void> deleteComment(
            @PathVariable String commentId,
            Authentication authentication) {

        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();

        commentService.deleteComment(commentId, principal.getId());

        return ResponseEntity.noContent().build();
    }
}
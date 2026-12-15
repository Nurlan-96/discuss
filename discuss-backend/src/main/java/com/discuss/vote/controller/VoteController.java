package com.discuss.vote.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.discuss.auth.security.CustomUserPrincipal;
import com.discuss.vote.dto.VoteRequest;
import com.discuss.vote.dto.VoteResponse;
import com.discuss.vote.service.VoteService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
public class VoteController {

    private final VoteService voteService;

    public VoteController(VoteService voteService) {
        this.voteService = voteService;
    }

    @PutMapping("/posts/{postId}/vote")
    public ResponseEntity<VoteResponse> voteOnPost(
            @PathVariable String postId,
            Authentication authentication,
            @Valid @RequestBody VoteRequest request) {

        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();

        return ResponseEntity.ok(
                voteService.voteOnPost(
                        postId,
                        principal.getId(),
                        request.getValue()
                )
        );
    }

    @DeleteMapping("/posts/{postId}/vote")
    public ResponseEntity<VoteResponse> removePostVote(
            @PathVariable String postId,
            Authentication authentication) {

        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();

        return ResponseEntity.ok(
                voteService.removePostVote(
                        postId,
                        principal.getId()
                )
        );
    }

    @PutMapping("/comments/{commentId}/vote")
    public ResponseEntity<VoteResponse> voteOnComment(
            @PathVariable String commentId,
            Authentication authentication,
            @Valid @RequestBody VoteRequest request) {

        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();

        return ResponseEntity.ok(
                voteService.voteOnComment(
                        commentId,
                        principal.getId(),
                        request.getValue()
                )
        );
    }

    @DeleteMapping("/comments/{commentId}/vote")
    public ResponseEntity<VoteResponse> removeCommentVote(
            @PathVariable String commentId,
            Authentication authentication) {

        CustomUserPrincipal principal =
                (CustomUserPrincipal) authentication.getPrincipal();

        return ResponseEntity.ok(
                voteService.removeCommentVote(
                        commentId,
                        principal.getId()
                )
        );
    }
}
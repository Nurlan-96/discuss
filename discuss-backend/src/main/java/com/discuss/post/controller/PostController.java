package com.discuss.post.controller;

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
import com.discuss.post.dto.CreatePostRequest;
import com.discuss.post.dto.PostPageResponse;
import com.discuss.post.dto.PostResponse;
import com.discuss.post.dto.UpdatePostRequest;
import com.discuss.post.service.PostService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/posts")
public class PostController {

    private final PostService postService;

    public PostController(PostService postService) {
        this.postService = postService;
    }

    @PostMapping
    public ResponseEntity<PostResponse> createPost(
            Authentication authentication,
            @Valid @RequestBody CreatePostRequest request) {

        CustomUserPrincipal principal
                = (CustomUserPrincipal) authentication.getPrincipal();

        PostResponse response = postService.createPost(
                principal.getId(),
                request
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<PostResponse> getPost(
            @PathVariable String id) {

        return ResponseEntity.ok(postService.getPost(id));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<PostResponse> updatePost(
            @PathVariable String id,
            Authentication authentication,
            @Valid @RequestBody UpdatePostRequest request) {

        CustomUserPrincipal principal
                = (CustomUserPrincipal) authentication.getPrincipal();

        PostResponse response = postService.updatePost(
                id,
                principal.getId(),
                request
        );

        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletePost(
            @PathVariable String id,
            Authentication authentication) {

        CustomUserPrincipal principal
                = (CustomUserPrincipal) authentication.getPrincipal();

        postService.deletePost(id, principal.getId());

        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ResponseEntity<PostPageResponse> getPosts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "newest") String sort) {

        return ResponseEntity.ok(
                postService.getPosts(page, size, sort)
        );
    }
}

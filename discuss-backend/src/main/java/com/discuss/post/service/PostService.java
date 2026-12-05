package com.discuss.post.service;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import com.discuss.comment.repository.CommentRepository;
import com.discuss.post.dto.CreatePostRequest;
import com.discuss.post.dto.PostPageResponse;
import com.discuss.post.dto.PostResponse;
import com.discuss.post.dto.UpdatePostRequest;
import com.discuss.post.exception.PostNotFoundException;
import com.discuss.post.exception.PostOwnershipException;
import com.discuss.post.model.Post;
import com.discuss.post.repository.PostRepository;

@Service
public class PostService {

    private final PostRepository postRepository;
    private final CommentRepository commentRepository;

    public PostService(
            PostRepository postRepository,
            CommentRepository commentRepository) {

        this.postRepository = postRepository;
        this.commentRepository = commentRepository;
    }

    // CREATE POST
    public PostResponse createPost(
            String authorId,
            CreatePostRequest request) {

        Post post = new Post();

        post.setTitle(request.getTitle().trim());
        post.setContent(normalizeOptional(request.getContent()));
        post.setUrl(normalizeOptional(request.getUrl()));
        post.setImageUrl(normalizeOptional(request.getImageUrl()));

        validatePostContent(
                post.getContent(),
                post.getUrl(),
                post.getImageUrl()
        );

        validateUrl(post.getUrl());
        validateUrl(post.getImageUrl());

        post.setAuthorId(authorId);
        post.setScore(0);
        post.setCommentCount(0);

        Instant now = Instant.now();

        post.setCreatedAt(now);
        post.setUpdatedAt(now);

        Post savedPost = postRepository.save(post);

        return mapToResponse(savedPost);
    }

    // GET SINGLE POST
    public PostResponse getPost(String postId) {

        Post post = findPost(postId);

        return mapToResponse(post);
    }

    // UPDATE POST
    public PostResponse updatePost(
            String postId,
            String userId,
            UpdatePostRequest request) {

        Post post = findPost(postId);

        verifyOwnership(post, userId);

        if (request.getTitle() != null) {
            post.setTitle(request.getTitle().trim());
        }

        if (request.getContent() != null) {
            post.setContent(normalizeOptional(request.getContent()));
        }

        if (request.getUrl() != null) {
            post.setUrl(normalizeOptional(request.getUrl()));
        }

        if (request.getImageUrl() != null) {
            post.setImageUrl(normalizeOptional(request.getImageUrl()));
        }

        validatePostContent(
                post.getContent(),
                post.getUrl(),
                post.getImageUrl()
        );

        validateUrl(post.getUrl());
        validateUrl(post.getImageUrl());

        post.setUpdatedAt(Instant.now());

        Post updatedPost = postRepository.save(post);

        return mapToResponse(updatedPost);
    }

    // DELETE POST
    public void deletePost(String postId, String userId) {

        Post post = findPost(postId);

        verifyOwnership(post, userId);

        commentRepository.deleteByPostId(postId);

        postRepository.delete(post);
    }

    // GET PAGINATED POSTS
    public PostPageResponse getPosts(int page, int size, String sort) {

        if (page < 0) {
            throw new IllegalArgumentException(
                    "Page cannot be negative."
            );
        }

        if (size < 1 || size > 100) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and 100."
            );
        }

        if (sort == null || sort.isBlank()) {
            sort = "newest";
        }

        Sort sorting = switch (sort.toLowerCase(Locale.ROOT)) {

            case "newest" ->
                Sort.by(
                Sort.Order.desc("createdAt"),
                Sort.Order.asc("id")
                );

            case "popular" ->
                Sort.by(
                Sort.Order.desc("score"),
                Sort.Order.asc("id")
                );

            default ->
                throw new IllegalArgumentException(
                        "Unsupported sort option. Use 'newest' or 'popular'."
                );
        };

        Pageable pageable = PageRequest.of(page, size, sorting);

        Page<Post> postPage = postRepository.findAll(pageable);

        List<PostResponse> posts = postPage.getContent()
                .stream()
                .map(this::mapToResponse)
                .toList();

        return new PostPageResponse(
                posts,
                postPage.getNumber(),
                postPage.getSize(),
                postPage.getTotalElements(),
                postPage.getTotalPages(),
                postPage.isLast()
        );
    }

    // FIND POST
    private Post findPost(String postId) {

        return postRepository.findById(postId)
                .orElseThrow(()
                        -> new PostNotFoundException("Post not found"));
    }

    // VERIFY POST OWNERSHIP
    private void verifyOwnership(Post post, String userId) {

        if (!post.getAuthorId().equals(userId)) {
            throw new PostOwnershipException(
                    "You are not allowed to modify this post"
            );
        }
    }

    // VALIDATE POST CONTENT
    private void validatePostContent(
            String content,
            String url,
            String imageUrl) {

        boolean hasContent = content != null;
        boolean hasUrl = url != null;
        boolean hasImage = imageUrl != null;

        if (!hasContent && !hasUrl && !hasImage) {
            throw new IllegalArgumentException(
                    "A post must contain text, a URL, or an image"
            );
        }
    }

    // VALIDATE URL
    private void validateUrl(String value) {

        if (value == null) {
            return;
        }

        try {
            URI uri = URI.create(value);

            String scheme = uri.getScheme();

            if (!uri.isAbsolute()
                    || uri.getHost() == null
                    || scheme == null
                    || !(scheme.equalsIgnoreCase("http")
                    || scheme.equalsIgnoreCase("https"))) {

                throw new IllegalArgumentException(
                        "Invalid URL: " + value
                );
            }

        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(
                    "Invalid URL: " + value
            );
        }
    }

    // NORMALIZE OPTIONAL FIELDS
    private String normalizeOptional(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }

    // MAP POST TO RESPONSE DTO
    private PostResponse mapToResponse(Post post) {

        PostResponse response = new PostResponse();

        response.setId(post.getId());
        response.setTitle(post.getTitle());
        response.setContent(post.getContent());
        response.setUrl(post.getUrl());
        response.setImageUrl(post.getImageUrl());
        response.setAuthorId(post.getAuthorId());
        response.setScore(post.getScore());
        response.setCommentCount(post.getCommentCount());
        response.setCreatedAt(post.getCreatedAt());
        response.setUpdatedAt(post.getUpdatedAt());

        return response;
    }
}

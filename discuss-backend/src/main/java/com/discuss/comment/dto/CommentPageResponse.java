package com.discuss.comment.dto;

import java.util.List;

public class CommentPageResponse {

    private List<CommentResponse> comments;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
    private boolean last;

    public CommentPageResponse(
            List<CommentResponse> comments,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean last) {

        this.comments = comments;
        this.page = page;
        this.size = size;
        this.totalElements = totalElements;
        this.totalPages = totalPages;
        this.last = last;
    }

    public List<CommentResponse> getComments() {
        return comments;
    }

    public int getPage() {
        return page;
    }

    public int getSize() {
        return size;
    }

    public long getTotalElements() {
        return totalElements;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public boolean isLast() {
        return last;
    }
}
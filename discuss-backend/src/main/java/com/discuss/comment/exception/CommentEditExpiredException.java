package com.discuss.comment.exception;

public class CommentEditExpiredException extends RuntimeException {

    public CommentEditExpiredException(String message) {
        super(message);
    }
}
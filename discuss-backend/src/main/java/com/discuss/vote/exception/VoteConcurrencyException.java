package com.discuss.vote.exception;

public class VoteConcurrencyException extends RuntimeException {

    public VoteConcurrencyException(String message) {
        super(message);
    }
}
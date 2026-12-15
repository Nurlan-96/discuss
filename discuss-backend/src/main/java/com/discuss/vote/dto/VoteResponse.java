package com.discuss.vote.dto;

public class VoteResponse {

    private String targetId;
    private int score;
    private int userVote;

    public VoteResponse(String targetId, int score, int userVote) {
        this.targetId = targetId;
        this.score = score;
        this.userVote = userVote;
    }

    public String getTargetId() {
        return targetId;
    }

    public int getScore() {
        return score;
    }

    public int getUserVote() {
        return userVote;
    }
}
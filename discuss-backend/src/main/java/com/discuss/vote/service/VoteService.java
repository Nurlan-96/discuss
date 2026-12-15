package com.discuss.vote.service;

import java.time.Instant;
import java.util.Optional;

import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import com.discuss.comment.exception.CommentNotFoundException;
import com.discuss.comment.model.Comment;
import com.discuss.comment.repository.CommentRepository;
import com.discuss.post.exception.PostNotFoundException;
import com.discuss.post.model.Post;
import com.discuss.post.repository.PostRepository;
import com.discuss.vote.dto.VoteResponse;
import com.discuss.vote.model.Vote;
import com.discuss.vote.model.VoteTargetType;
import com.discuss.vote.repository.VoteRepository;

@Service
public class VoteService {

    private final VoteRepository voteRepository;
    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final MongoTemplate mongoTemplate;

    public VoteService(
            VoteRepository voteRepository,
            PostRepository postRepository,
            CommentRepository commentRepository,
            MongoTemplate mongoTemplate) {

        this.voteRepository = voteRepository;
        this.postRepository = postRepository;
        this.commentRepository = commentRepository;
        this.mongoTemplate = mongoTemplate;
    }

    public VoteResponse voteOnPost(
            String postId,
            String userId,
            int value) {

        Post post = postRepository.findById(postId)
                .orElseThrow(() ->
                        new PostNotFoundException("Post not found"));

        if (post.getAuthorId().equals(userId)) {
            throw new IllegalArgumentException(
                    "You cannot vote on your own post"
            );
        }

        return castVote(postId, userId, VoteTargetType.POST, value);
    }

    public VoteResponse voteOnComment(
            String commentId,
            String userId,
            int value) {

        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() ->
                        new CommentNotFoundException("Comment not found"));

        if (comment.isDeleted()) {
            throw new IllegalArgumentException(
                    "You cannot vote on a deleted comment"
            );
        }

        if (comment.getAuthorId().equals(userId)) {
            throw new IllegalArgumentException(
                    "You cannot vote on your own comment"
            );
        }

        return castVote(commentId, userId, VoteTargetType.COMMENT, value);
    }

    public VoteResponse removePostVote(
            String postId,
            String userId) {

        if (!postRepository.existsById(postId)) {
            throw new PostNotFoundException("Post not found");
        }

        return removeVote(postId, userId, VoteTargetType.POST);
    }

    public VoteResponse removeCommentVote(
            String commentId,
            String userId) {

        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() ->
                        new CommentNotFoundException("Comment not found"));

        return removeVote(commentId, userId, VoteTargetType.COMMENT);
    }

    private VoteResponse castVote(
            String targetId,
            String userId,
            VoteTargetType targetType,
            int value) {

        validateVoteValue(value);

        Optional<Vote> existingVote =
                voteRepository.findByUserIdAndTargetTypeAndTargetId(
                        userId,
                        targetType,
                        targetId
                );

        Instant now = Instant.now();
        int scoreDifference;

        if (existingVote.isPresent()) {

            Vote vote = existingVote.get();

            scoreDifference = value - vote.getValue();

            if (scoreDifference == 0) {
                return createResponse(targetId, targetType, userId, value);
            }

            vote.setValue(value);
            vote.setUpdatedAt(now);

            voteRepository.save(vote);

        } else {

            Vote vote = new Vote();

            vote.setUserId(userId);
            vote.setTargetId(targetId);
            vote.setTargetType(targetType);
            vote.setValue(value);
            vote.setCreatedAt(now);
            vote.setUpdatedAt(now);

            voteRepository.save(vote);

            scoreDifference = value;
        }

        updateTargetScore(targetId, targetType, scoreDifference);

        return createResponse(targetId, targetType, userId, value);
    }

    private VoteResponse removeVote(
            String targetId,
            String userId,
            VoteTargetType targetType) {

        Optional<Vote> existingVote =
                voteRepository.findByUserIdAndTargetTypeAndTargetId(
                        userId,
                        targetType,
                        targetId
                );

        if (existingVote.isPresent()) {

            Vote vote = existingVote.get();

            voteRepository.delete(vote);

            updateTargetScore(
                    targetId,
                    targetType,
                    -vote.getValue()
            );
        }

        return createResponse(targetId, targetType, userId, 0);
    }

    private void updateTargetScore(
            String targetId,
            VoteTargetType targetType,
            int difference) {

        Query query = Query.query(
                Criteria.where("_id").is(targetId)
        );

        Update update = new Update().inc("score", difference);

        switch (targetType) {
            case POST -> mongoTemplate.updateFirst(query, update, Post.class);
            case COMMENT -> mongoTemplate.updateFirst(query, update, Comment.class);
        }
    }

    private VoteResponse createResponse(
            String targetId,
            VoteTargetType targetType,
            String userId,
            int userVote) {

        int score = switch (targetType) {
            case POST -> postRepository.findById(targetId)
                    .orElseThrow(() ->
                            new PostNotFoundException("Post not found"))
                    .getScore();

            case COMMENT -> commentRepository.findById(targetId)
                    .orElseThrow(() ->
                            new CommentNotFoundException("Comment not found"))
                    .getScore();
        };

        return new VoteResponse(targetId, score, userVote);
    }

    private void validateVoteValue(int value) {
        if (value != 1 && value != -1) {
            throw new IllegalArgumentException(
                    "Vote value must be 1 or -1"
            );
        }
    }
}
package com.discuss.vote.service;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.discuss.comment.exception.CommentNotFoundException;
import com.discuss.comment.model.Comment;
import com.discuss.comment.repository.CommentRepository;
import com.discuss.post.exception.PostNotFoundException;
import com.discuss.post.model.Post;
import com.discuss.post.repository.PostRepository;
import com.discuss.vote.dto.VoteResponse;
import com.discuss.vote.exception.VoteConcurrencyException;
import com.discuss.vote.model.Vote;
import com.discuss.vote.model.VoteTargetType;
import com.discuss.vote.repository.VoteRepository;
import com.mongodb.MongoException;

@Service
public class VoteService {

    private static final int MAX_RETRIES = 20;

    private final VoteRepository voteRepository;
    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final MongoTemplate mongoTemplate;
    private final TransactionTemplate transactionTemplate;

    public VoteService(
            VoteRepository voteRepository,
            PostRepository postRepository,
            CommentRepository commentRepository,
            MongoTemplate mongoTemplate,
            TransactionTemplate transactionTemplate) {

        this.voteRepository = voteRepository;
        this.postRepository = postRepository;
        this.commentRepository = commentRepository;
        this.mongoTemplate = mongoTemplate;
        this.transactionTemplate = transactionTemplate;
    }

    public VoteResponse voteOnPost(
            String postId,
            String userId,
            int value) {

        validateVoteValue(value);

        return executeWithRetry(() -> transactionTemplate.execute(status -> {
            Post post = postRepository.findById(postId)
                    .orElseThrow(()
                            -> new PostNotFoundException("Post not found"));

            if (userId.equals(post.getAuthorId())) {
                throw new IllegalArgumentException(
                        "You cannot vote on your own post");
            }

            return castVote(postId, userId, VoteTargetType.POST, value);
        }));
    }

    public VoteResponse voteOnComment(
            String commentId,
            String userId,
            int value) {

        validateVoteValue(value);

        return executeWithRetry(() -> transactionTemplate.execute(status -> {
            Comment comment = commentRepository.findById(commentId)
                    .orElseThrow(()
                            -> new CommentNotFoundException("Comment not found"));

            if (comment.isDeleted()) {
                throw new IllegalArgumentException(
                        "You cannot vote on a deleted comment");
            }

            if (userId.equals(comment.getAuthorId())) {
                throw new IllegalArgumentException(
                        "You cannot vote on your own comment");
            }

            return castVote(
                    commentId, userId, VoteTargetType.COMMENT, value);
        }));
    }

    public VoteResponse removePostVote(
            String postId,
            String userId) {

        return executeWithRetry(() -> transactionTemplate.execute(status -> {
            if (!postRepository.existsById(postId)) {
                throw new PostNotFoundException("Post not found");
            }

            return removeVote(postId, userId, VoteTargetType.POST);
        }));
    }

    public VoteResponse removeCommentVote(
            String commentId,
            String userId) {

        return executeWithRetry(() -> transactionTemplate.execute(status -> {
            if (!commentRepository.existsById(commentId)) {
                throw new CommentNotFoundException("Comment not found");
            }

            return removeVote(commentId, userId, VoteTargetType.COMMENT);
        }));
    }

    private VoteResponse castVote(
            String targetId,
            String userId,
            VoteTargetType targetType,
            int value) {

        Optional<Vote> existingVote
                = voteRepository.findByUserIdAndTargetTypeAndTargetId(
                        userId, targetType, targetId);

        Instant now = Instant.now();

        if (existingVote.isPresent()) {
            Vote vote = existingVote.get();
            int oldValue = vote.getValue();

            if (oldValue == value) {
                return createResponse(targetId, targetType, value);
            }

            Query voteQuery = Query.query(
                    Criteria.where("_id").is(vote.getId())
                            .and("value").is(oldValue));

            Update voteUpdate = new Update()
                    .set("value", value)
                    .set("updatedAt", now);

            if (mongoTemplate.updateFirst(
                    voteQuery, voteUpdate, Vote.class).getModifiedCount() != 1) {

                throw new VoteConcurrencyException(
                        "Vote changed while processing the request");
            }

            updateTargetScore(targetId, targetType, value - oldValue);

        } else {
            Vote vote = new Vote();
            vote.setUserId(userId);
            vote.setTargetId(targetId);
            vote.setTargetType(targetType);
            vote.setValue(value);
            vote.setCreatedAt(now);
            vote.setUpdatedAt(now);

            // The unique compound index protects against duplicate votes.
            mongoTemplate.insert(vote);

            updateTargetScore(targetId, targetType, value);
        }

        return createResponse(targetId, targetType, value);
    }

    private VoteResponse removeVote(
            String targetId,
            String userId,
            VoteTargetType targetType) {

        Optional<Vote> existingVote
                = voteRepository.findByUserIdAndTargetTypeAndTargetId(
                        userId, targetType, targetId);

        if (existingVote.isPresent()) {
            Vote vote = existingVote.get();

            Query voteQuery = Query.query(
                    Criteria.where("_id").is(vote.getId())
                            .and("value").is(vote.getValue()));

            if (mongoTemplate.remove(voteQuery, Vote.class)
                    .getDeletedCount() != 1) {

                throw new VoteConcurrencyException(
                        "Vote changed while processing the request");
            }

            updateTargetScore(
                    targetId, targetType, -vote.getValue());
        }

        return createResponse(targetId, targetType, 0);
    }

    private void updateTargetScore(
            String targetId,
            VoteTargetType targetType,
            int difference) {

        Query query = Query.query(
                Criteria.where("_id").is(targetId));

        Update update = new Update().inc("score", difference);

        long modifiedCount = switch (targetType) {
            case POST ->
                mongoTemplate.updateFirst(
                query, update, Post.class).getModifiedCount();

            case COMMENT ->
                mongoTemplate.updateFirst(
                query, update, Comment.class).getModifiedCount();
        };

        if (modifiedCount != 1) {
            throw new VoteConcurrencyException(
                    "Could not update target score");
        }
    }

    private VoteResponse createResponse(
            String targetId,
            VoteTargetType targetType,
            int userVote) {

        int score = switch (targetType) {
            case POST ->
                postRepository.findById(targetId)
                .orElseThrow(()
                -> new PostNotFoundException("Post not found"))
                .getScore();

            case COMMENT ->
                commentRepository.findById(targetId)
                .orElseThrow(()
                -> new CommentNotFoundException("Comment not found"))
                .getScore();
        };

        return new VoteResponse(targetId, score, userVote);
    }

    private void validateVoteValue(int value) {
        if (value != 1 && value != -1) {
            throw new IllegalArgumentException(
                    "Vote value must be 1 or -1");
        }
    }

    private <T> T executeWithRetry(
            java.util.function.Supplier<T> operation) {

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                return operation.get();

            } catch (RuntimeException exception) {

                if (!isRetryable(exception) || attempt == MAX_RETRIES) {
                    throw exception;
                }

                long exponentialDelay = Math.min(
                        100L * (1L << Math.min(attempt - 1, 4)),
                        1600L);

                long jitter = ThreadLocalRandom.current()
                        .nextLong(50L, 251L);

                try {
                    Thread.sleep(exponentialDelay + jitter);

                } catch (InterruptedException interruptedException) {
                    Thread.currentThread().interrupt();

                    throw new IllegalStateException(
                            "Interrupted while retrying vote operation",
                            interruptedException);
                }
            }
        }

        throw new IllegalStateException("Vote operation failed");
    }

    private boolean isRetryable(Throwable exception) {
        Throwable current = exception;

        while (current != null) {
            if (current instanceof VoteConcurrencyException
                    || current instanceof DuplicateKeyException
                    || current instanceof TransientDataAccessException
                    || current instanceof OptimisticLockingFailureException) {
                return true;
            }

            if (current instanceof MongoException mongoException
                    && mongoException.hasErrorLabel(
                            MongoException.TRANSIENT_TRANSACTION_ERROR_LABEL)) {
                return true;
            }

            current = current.getCause();
        }

        return false;
    }
}

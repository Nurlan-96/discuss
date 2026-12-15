package com.discuss.vote.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import com.discuss.post.model.Post;
import com.discuss.vote.dto.VoteResponse;
import com.discuss.vote.model.Vote;

@SpringBootTest
class VoteConcurrencyIntegrationTest {

    private static final int CONCURRENT_USERS = 16;

    @Autowired
    private VoteService voteService;

    @Autowired
    private MongoTemplate mongoTemplate;

    private String testPostId;
    private String postAuthorId;

    @BeforeEach
    void setUp() {
        testPostId = UUID.randomUUID().toString();
        postAuthorId = "test-author-" + UUID.randomUUID();

        Post post = new Post();
        post.setId(testPostId);
        post.setTitle("Concurrency test post");
        post.setContent("Test content");
        post.setAuthorId(postAuthorId);
        post.setScore(0);
        post.setCommentCount(0);
        post.setCreatedAt(Instant.now());
        post.setUpdatedAt(Instant.now());

        mongoTemplate.save(post);
    }

    @AfterEach
    void cleanUp() {
        if (testPostId == null) {
            return;
        }

        mongoTemplate.remove(
                Query.query(Criteria.where("targetId").is(testPostId)),
                Vote.class);

        mongoTemplate.remove(
                Query.query(Criteria.where("_id").is(testPostId)),
                Post.class);
    }

    @Test
    void concurrentVotesFromDifferentUsersShouldNotLoseScoreUpdates()
            throws Exception {

        // Arrange: create 16 simultaneous voting requests.
        List<VoteResponse> responses = runConcurrently(
                CONCURRENT_USERS,
                index -> {
                    String userId = "test-user-" + index + "-" + UUID.randomUUID();

                    int voteValue = index % 2 == 0 ? 1 : -1;

                    return voteService.voteOnPost(
                            testPostId, userId, voteValue);
                });

        // Assert: every request completed.
        assertEquals(CONCURRENT_USERS, responses.size());

        // Retrieve the actual votes from MongoDB.
        List<Vote> votes = findVotes();

        assertEquals(CONCURRENT_USERS, votes.size());

        int calculatedScore = votes.stream()
                .mapToInt(Vote::getValue)
                .sum();

        Post updatedPost = mongoTemplate.findById(testPostId, Post.class);

        assertNotNull(updatedPost);

        // The stored score must equal the sum of all active votes.
        assertEquals(calculatedScore, updatedPost.getScore());

        // Eight upvotes and eight downvotes should result in zero.
        assertEquals(0, calculatedScore);
    }

    @Test
    void concurrentVotesFromSameUserShouldNotCreateDuplicateVotes()
            throws Exception {

        // Arrange: all requests belong to the same user.
        String userId = "test-user-" + UUID.randomUUID();

        List<VoteResponse> responses = runConcurrently(
                12,
                index -> voteService.voteOnPost(
                        testPostId, userId, 1));

        assertEquals(12, responses.size());

        // There must be exactly one active vote for this user.
        List<Vote> votes = findVotes();

        assertEquals(1, votes.size());
        assertEquals(userId, votes.getFirst().getUserId());
        assertEquals(1, votes.getFirst().getValue());

        Post updatedPost = mongoTemplate.findById(testPostId, Post.class);

        assertNotNull(updatedPost);
        assertEquals(1, updatedPost.getScore());
    }

    private List<Vote> findVotes() {
        return mongoTemplate.find(
                Query.query(Criteria.where("targetId").is(testPostId)),
                Vote.class);
    }

    private List<VoteResponse> runConcurrently(
            int requestCount,
            IntFunction<VoteResponse> operation) throws Exception {

        ExecutorService executor
                = Executors.newFixedThreadPool(requestCount);

        CountDownLatch ready = new CountDownLatch(requestCount);
        CountDownLatch start = new CountDownLatch(1);

        List<Future<VoteResponse>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < requestCount; i++) {
                final int index = i;

                futures.add(executor.submit(() -> {
                    ready.countDown();

                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException(
                                "Timed out waiting for concurrent test start");
                    }

                    return operation.apply(index);
                }));
            }

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS),
                    "Not all voting threads became ready");

            // Release all threads at approximately the same time.
            start.countDown();

            List<VoteResponse> responses = new ArrayList<>();

            for (Future<VoteResponse> future : futures) {
                responses.add(future.get(30, TimeUnit.SECONDS));
            }

            return responses;

        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void concurrentVoteChangesShouldNotCorruptScore() throws Exception {

        // Arrange: create one existing upvote.
        String userId = "test-user-" + UUID.randomUUID();

        voteService.voteOnPost(testPostId, userId, 1);

        // Act: concurrently change the same vote to a downvote.
        List<VoteResponse> responses = runConcurrently(
                12,
                index -> voteService.voteOnPost(
                        testPostId, userId, -1));

        assertEquals(12, responses.size());

        // Assert: exactly one vote must remain.
        List<Vote> votes = findVotes();

        assertEquals(1, votes.size());
        assertEquals(userId, votes.getFirst().getUserId());
        assertEquals(-1, votes.getFirst().getValue());

        // The score must reflect the final vote, not every request.
        Post updatedPost = mongoTemplate.findById(testPostId, Post.class);

        assertNotNull(updatedPost);
        assertEquals(-1, updatedPost.getScore());
    }

    @Test
    void concurrentVoteRemovalsShouldNotCorruptScore() throws Exception {

        // Arrange: create an existing upvote.
        String userId = "test-user-" + UUID.randomUUID();

        voteService.voteOnPost(testPostId, userId, 1);

        // Act: concurrently remove the same vote.
        List<VoteResponse> responses = runConcurrently(
                12,
                index -> voteService.removePostVote(testPostId, userId));

        assertEquals(12, responses.size());

        // Assert: the vote should be removed exactly once.
        List<Vote> votes = findVotes();

        assertTrue(votes.isEmpty());

        Post updatedPost = mongoTemplate.findById(testPostId, Post.class);

        assertNotNull(updatedPost);
        assertEquals(0, updatedPost.getScore());
    }
}

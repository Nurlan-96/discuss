package com.discuss.vote.repository;

import java.util.Optional;

import org.springframework.data.mongodb.repository.MongoRepository;

import com.discuss.vote.model.Vote;
import com.discuss.vote.model.VoteTargetType;

public interface VoteRepository extends MongoRepository<Vote, String> {

    Optional<Vote> findByUserIdAndTargetTypeAndTargetId(
            String userId,
            VoteTargetType targetType,
            String targetId
    );
}
package com.discuss.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.MongoDatabaseFactory;
import org.springframework.data.mongodb.MongoTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.mongodb.MongoException;

@Configuration
public class MongoTransactionConfig {

    private static final int MAX_COMMIT_RETRIES = 5;

    @Bean
    public MongoTransactionManager transactionManager(
            MongoDatabaseFactory databaseFactory) {

        return new RetryableMongoTransactionManager(databaseFactory);
    }

    @Bean
    public TransactionTemplate transactionTemplate(
            MongoTransactionManager transactionManager) {

        return new TransactionTemplate(transactionManager);
    }

    private static class RetryableMongoTransactionManager
            extends MongoTransactionManager {

        public RetryableMongoTransactionManager(
                MongoDatabaseFactory databaseFactory) {

            super(databaseFactory);
        }

        @Override
        protected void doCommit(
                MongoTransactionObject transactionObject) throws Exception {

            for (int attempt = 1; attempt <= MAX_COMMIT_RETRIES; attempt++) {
                try {
                    transactionObject.commitTransaction();
                    return;
                } catch (MongoException exception) {

                    if (!exception.hasErrorLabel(
                            MongoException.UNKNOWN_TRANSACTION_COMMIT_RESULT_LABEL)
                            || attempt == MAX_COMMIT_RETRIES) {

                        throw exception;
                    }

                    try {
                        Thread.sleep(100L * attempt);
                    } catch (InterruptedException interruptedException) {
                        Thread.currentThread().interrupt();

                        throw new IllegalStateException(
                                "Interrupted while retrying transaction commit",
                                interruptedException);
                    }
                }
            }
        }
    }
}
package com.banking.service;

import com.banking.repository.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

@SpringJUnitConfig(TransactionServiceWiringTest.TestConfiguration.class)
class TransactionServiceWiringTest {

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private TransactionAttemptRecorder attemptRecorder;

    @Test
    void springConstructsServiceWithRequiredAttemptRecorder() {
        assertNotNull(transactionService);
        assertNotNull(attemptRecorder);
    }

    @Configuration(proxyBeanMethods = false)
    @Import(TransactionService.class)
    static class TestConfiguration {

        @Bean
        TransactionExecutor transactionExecutor() {
            return mock(TransactionExecutor.class);
        }

        @Bean
        TransactionProcessor transactionProcessor() {
            return mock(TransactionProcessor.class);
        }

        @Bean
        TransactionFailureRecorder transactionFailureRecorder() {
            return mock(TransactionFailureRecorder.class);
        }

        @Bean
        TransactionAttemptRecorder transactionAttemptRecorder() {
            return mock(TransactionAttemptRecorder.class);
        }

        @Bean
        TransactionRepository transactionRepository() {
            return mock(TransactionRepository.class);
        }
    }
}

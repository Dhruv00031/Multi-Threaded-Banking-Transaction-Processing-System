package com.banking.service;

import com.banking.dto.TransactionResponse;

record ProcessingResult(
        TransactionResponse response,
        RuntimeException rejection,
        String workerThreadName,
        Long durationMs) {

    ProcessingResult(TransactionResponse response, RuntimeException rejection) {
        this(response, rejection, null, null);
    }
}

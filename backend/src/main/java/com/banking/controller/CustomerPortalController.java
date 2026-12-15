package com.banking.controller;

import com.banking.dto.CustomerAccountResponse;
import com.banking.dto.CustomerProfileResponse;
import com.banking.dto.CustomerTransactionResponse;
import com.banking.dto.CustomerTransferResponse;
import com.banking.dto.TransferRequest;
import com.banking.dto.report.PageResponse;
import com.banking.service.CustomerPortalService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/customer")
public class CustomerPortalController {

    private final CustomerPortalService customerPortalService;

    public CustomerPortalController(CustomerPortalService customerPortalService) {
        this.customerPortalService = customerPortalService;
    }

    @GetMapping("/profile")
    public CustomerProfileResponse profile(Authentication authentication) {
        return customerPortalService.profile(authentication.getName());
    }

    @GetMapping("/accounts")
    public List<CustomerAccountResponse> accounts(Authentication authentication) {
        return customerPortalService.accounts(authentication.getName());
    }

    @GetMapping("/accounts/{accountId}")
    public CustomerAccountResponse account(
            Authentication authentication, @PathVariable String accountId) {
        return customerPortalService.account(authentication.getName(), accountId);
    }

    @GetMapping("/transactions")
    public PageResponse<CustomerTransactionResponse> transactions(
            Authentication authentication,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return customerPortalService.transactions(authentication.getName(), page, size);
    }

    @PostMapping("/transfers")
    public ResponseEntity<CustomerTransferResponse> transfer(
            Authentication authentication, @Valid @RequestBody TransferRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(customerPortalService.transfer(authentication.getName(), request));
    }
}

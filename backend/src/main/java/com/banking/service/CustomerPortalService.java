package com.banking.service;

import com.banking.dto.CustomerAccountResponse;
import com.banking.dto.CustomerProfileResponse;
import com.banking.dto.CustomerTransactionResponse;
import com.banking.dto.CustomerTransferResponse;
import com.banking.dto.TransferRequest;
import com.banking.dto.report.CustomerTransactionHistoryRow;
import com.banking.dto.report.PageResponse;
import com.banking.exception.AccountNotFoundException;
import com.banking.exception.CustomerNotFoundException;
import com.banking.model.Customer;
import com.banking.model.CustomerUser;
import com.banking.repository.AccountRepository;
import com.banking.repository.CustomerRepository;
import com.banking.repository.CustomerUserRepository;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CustomerPortalService {

    private final CustomerUserRepository customerUserRepository;
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final ReportService reportService;
    private final TransactionService transactionService;

    public CustomerPortalService(
            CustomerUserRepository customerUserRepository,
            CustomerRepository customerRepository,
            AccountRepository accountRepository,
            ReportService reportService,
            TransactionService transactionService) {
        this.customerUserRepository = customerUserRepository;
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.reportService = reportService;
        this.transactionService = transactionService;
    }

    public CustomerProfileResponse profile(String username) {
        Customer customer = customer(username);
        return new CustomerProfileResponse(
                customer.customerId(), customer.fullName(), customer.email(), customer.phone());
    }

    public List<CustomerAccountResponse> accounts(String username) {
        return accountRepository.findAllByCustomerId(customerId(username)).stream()
                .map(CustomerPortalService::accountResponse)
                .toList();
    }

    public CustomerAccountResponse account(String username, String accountId) {
        String customerId = customerId(username);
        return accountRepository.findByIdAndCustomerId(accountId, customerId)
                .map(CustomerPortalService::accountResponse)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    public PageResponse<CustomerTransactionResponse> transactions(
            String username, int page, int size) {
        PageResponse<CustomerTransactionHistoryRow> history =
                reportService.getCustomerTransactions(customerId(username), null, null, null, null, page, size);
        List<CustomerTransactionResponse> content = history.content().stream()
                .map(row -> new CustomerTransactionResponse(
                        row.transactionId(),
                        row.transactionType(),
                        row.amount(),
                        row.status(),
                        row.description(),
                        row.createdAt()))
                .toList();
        return new PageResponse<>(
                content, history.page(), history.size(), history.totalElements(), history.totalPages());
    }

    public CustomerTransferResponse transfer(String username, TransferRequest request) {
        var result = transactionService.transferForCustomer(request, customerId(username));
        return new CustomerTransferResponse(
                result.transactionId(),
                result.transactionType(),
                result.status(),
                result.amount(),
                result.createdAt());
    }

    private Customer customer(String username) {
        return customerRepository.findById(customerId(username))
                .orElseThrow(() -> new CustomerNotFoundException("Authenticated customer profile was not found"));
    }

    private String customerId(String username) {
        CustomerUser user = customerUserRepository.findByUsername(username)
                .orElseThrow(() -> new CustomerNotFoundException("Authenticated customer profile was not found"));
        return user.customerId();
    }

    private static CustomerAccountResponse accountResponse(com.banking.model.Account account) {
        return new CustomerAccountResponse(
                account.accountId(),
                account.accountType(),
                account.balance(),
                account.status(),
                account.createdAt());
    }
}

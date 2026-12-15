package com.banking.service;

import com.banking.dto.CustomerTransferResponse;
import com.banking.dto.TransactionResponse;
import com.banking.dto.TransferRequest;
import com.banking.enums.TransactionStatus;
import com.banking.enums.TransactionType;
import com.banking.exception.AccountNotFoundException;
import com.banking.model.CustomerUser;
import com.banking.repository.AccountRepository;
import com.banking.repository.CustomerRepository;
import com.banking.repository.CustomerUserRepository;
import com.banking.dto.report.PageResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CustomerPortalServiceTest {

    private final CustomerUserRepository users = mock(CustomerUserRepository.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final ReportService reports = mock(ReportService.class);
    private final TransactionService transactions = mock(TransactionService.class);
    private final CustomerPortalService service =
            new CustomerPortalService(users, customers, accounts, reports, transactions);

    @Test
    void accountLookupScopesQueryToTheAuthenticatedCustomer() {
        when(users.findByUsername("test-user")).thenReturn(Optional.of(customerUser()));
        when(accounts.findByIdAndCustomerId("ACC-B", "CUST-A")).thenReturn(Optional.empty());

        AccountNotFoundException error = assertThrows(
                AccountNotFoundException.class, () -> service.account("test-user", "ACC-B"));

        assertEquals("Account 'ACC-B' was not found", error.getMessage());
        verify(accounts).findByIdAndCustomerId("ACC-B", "CUST-A");
    }

    @Test
    void transferUsesPrincipalCustomerAndReturnsNoAccountBalances() {
        when(users.findByUsername("test-user")).thenReturn(Optional.of(customerUser()));
        TransferRequest request = new TransferRequest(
                "TXN-1", "ACC-A", "ACC-B", new BigDecimal("10.00"), null);
        when(transactions.transferForCustomer(request, "CUST-A")).thenReturn(new TransactionResponse(
                "TXN-1", TransactionType.TRANSFER, TransactionStatus.SUCCESS,
                new BigDecimal("10.00"), "ACC-A", "ACC-B", new BigDecimal("90.00"),
                new BigDecimal("110.00"), LocalDateTime.now()));

        CustomerTransferResponse response = service.transfer("test-user", request);

        assertEquals("TXN-1", response.transactionId());
        assertEquals(TransactionStatus.SUCCESS, response.status());
        verify(transactions).transferForCustomer(request, "CUST-A");
        org.junit.jupiter.api.Assertions.assertFalse(
                java.util.Arrays.stream(response.getClass().getRecordComponents())
                        .anyMatch(component -> component.getName().toLowerCase().contains("balance")));
    }

    private CustomerUser customerUser() {
        return new CustomerUser(
                "CUS-1",
                "CUST-A",
                "test-user",
                "ARTIFICIAL_TEST_HASH",
                "ROLE_CUSTOMER",
                true);
    }
}

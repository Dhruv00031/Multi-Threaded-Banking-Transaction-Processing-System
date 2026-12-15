package com.banking.security;

import com.banking.model.CustomerUser;
import com.banking.repository.CustomerUserRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class CustomerUserDetailsService implements UserDetailsService {

    private final CustomerUserRepository customerUserRepository;

    public CustomerUserDetailsService(CustomerUserRepository customerUserRepository) {
        this.customerUserRepository = customerUserRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        CustomerUser customer = customerUserRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
        return User.withUsername(customer.username())
                .password(customer.passwordHash())
                .authorities("ROLE_CUSTOMER")
                .disabled(!customer.enabled())
                .build();
    }
}

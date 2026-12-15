package com.banking.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;

public final class CustomerLoginAuthenticationToken extends AbstractAuthenticationToken {

    private final String username;
    private final String password;

    public CustomerLoginAuthenticationToken(String username, String password) {
        super(AuthorityUtils.NO_AUTHORITIES);
        this.username = username;
        this.password = password;
        setAuthenticated(false);
    }

    @Override
    public Object getCredentials() {
        return password;
    }

    @Override
    public Object getPrincipal() {
        return username;
    }
}

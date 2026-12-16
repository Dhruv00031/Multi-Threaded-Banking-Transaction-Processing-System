package com.banking.security;

import com.banking.repository.AdminUserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();
    }

    @Bean
    public DaoAuthenticationProvider adminAuthenticationProvider(
            CustomUserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(
            DaoAuthenticationProvider adminAuthenticationProvider,
            CustomerAuthenticationProvider customerAuthenticationProvider) {
        return new ProviderManager(List.of(
                adminAuthenticationProvider,
                customerAuthenticationProvider));
    }

    @Bean
    public CsrfTokenRepository csrfTokenRepository() {
        return CookieCsrfTokenRepository.withHttpOnlyFalse();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public SessionAuthenticationStrategy customerSessionAuthenticationStrategy() {
        return new ChangeSessionIdAuthenticationStrategy();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AuthenticationManager authenticationManager,
            CsrfTokenRepository csrfTokenRepository,
            SecurityContextRepository securityContextRepository,
            AdminUserRepository adminUserRepository,
            ObjectMapper objectMapper) throws Exception {

        http
            .authenticationManager(authenticationManager)
            .securityContext(context -> context.securityContextRepository(securityContextRepository))
            .csrf(csrf -> csrf.csrfTokenRepository(csrfTokenRepository))
            .sessionManagement(session -> session
                    .sessionFixation(fixation -> fixation.changeSessionId())
                    .sessionConcurrency(concurrency -> concurrency.maximumSessions(1)))
            .authorizeHttpRequests(authorize -> authorize
                    .requestMatchers(
                            "/login.html",
                            "/css/**",
                            "/js/**",
                            "/images/**",
                            "/favicon.ico",
                            "/api/auth/login",
                            "/api/auth/csrf",
                            "/api/customer/auth/login")
                    .permitAll()
                    .requestMatchers("/api/auth/me", "/api/auth/logout")
                    .authenticated()
                    .requestMatchers("/customer.html", "/api/customer/**")
                    .hasRole("CUSTOMER")
                    .requestMatchers(
                            "/reports.html",
                            "/performance.html",
                            "/audit.html",
                            "/api/reports/**",
                            "/api/admin/**",
                            "/api/transactions/executor/stats")
                    .hasRole("ADMIN")
                    .requestMatchers(
                            "/",
                            "/index.html",
                            "/accounts.html",
                            "/customers.html",
                            "/deposit.html",
                            "/withdrawal.html",
                            "/transfer.html",
                            "/transactions.html",
                            "/monitor.html",
                            "/api/**")
                    .hasRole("ADMIN")
                    .anyRequest().denyAll())
            .exceptionHandling(exceptions -> exceptions
                    .authenticationEntryPoint((request, response, exception) ->
                            authenticationRequired(request, response, objectMapper))
                    .accessDeniedHandler((request, response, exception) ->
                            accessDenied(request, response, objectMapper)))
            .formLogin(form -> form
                    .loginPage("/login.html")
                    .loginProcessingUrl("/api/auth/login")
                    .usernameParameter("username")
                    .passwordParameter("password")
                    .successHandler(loginSuccessHandler(
                            csrfTokenRepository,
                            adminUserRepository,
                            objectMapper))
                    .failureHandler(loginFailureHandler(objectMapper)))
            .logout(logout -> logout
                    .logoutUrl("/api/auth/logout")
                    .invalidateHttpSession(true)
                    .clearAuthentication(true)
                    .deleteCookies("JSESSIONID", "XSRF-TOKEN")
                    .logoutSuccessHandler(logoutSuccessHandler(objectMapper)))
            .headers(headers -> headers
                    .cacheControl(Customizer.withDefaults())
                    .frameOptions(frame -> frame.sameOrigin()));

        return http.build();
    }

    private AuthenticationSuccessHandler loginSuccessHandler(
            CsrfTokenRepository csrfTokenRepository,
            AdminUserRepository adminUserRepository,
            ObjectMapper objectMapper) {
        return (request, response, authentication) -> {
            CsrfToken token = csrfTokenRepository.generateToken(request);
            csrfTokenRepository.saveToken(token, request, response);
            response.setHeader(token.getHeaderName(), token.getToken());
            response.setHeader("Cache-Control", "no-store");
            response.setStatus(HttpStatus.OK.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);

            var value = adminUserRepository.findByUsername(authentication.getName())
                    .map(admin -> Map.of(
                            "username", admin.username(),
                            "fullName", admin.fullName(),
                            "role", "ROLE_ADMIN"))
                    .orElseGet(() -> Map.of(
                            "username", authentication.getName(),
                            "fullName", authentication.getName(),
                            "role", "ROLE_ADMIN"));
            LOGGER.info("securityEvent=LOGIN_SUCCESS username={}", safeLog(authentication.getName()));
            objectMapper.writeValue(response.getOutputStream(), value);
        };
    }

    private AuthenticationFailureHandler loginFailureHandler(ObjectMapper objectMapper) {
        return (request, response, exception) -> {
            String username = request.getParameter("username");
            LOGGER.warn("securityEvent=LOGIN_FAILURE username={}",
                    safeLog(username == null ? "unknown" : username));
            response.setHeader("Cache-Control", "no-store");
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            writeJson(objectMapper, response, Map.of(
                    "error", "Unauthorized",
                    "message", "Invalid username or password"));
        };
    }

    private LogoutSuccessHandler logoutSuccessHandler(ObjectMapper objectMapper) {
        return (request, response, authentication) -> {
            LOGGER.info("securityEvent=LOGOUT username={}",
                    authentication == null ? "unknown" : safeLog(authentication.getName()));
            response.setHeader("Cache-Control", "no-store");
            response.setStatus(HttpStatus.OK.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            writeJson(objectMapper, response, Map.of(
                    "loggedOut", true,
                    "timestamp", Instant.now().toString()));
        };
    }

    private void authenticationRequired(
            HttpServletRequest request,
            HttpServletResponse response,
            ObjectMapper objectMapper) throws IOException {
        LOGGER.warn("securityEvent=UNAUTHORIZED_REQUEST path={} thread={}",
                safeLog(request.getRequestURI()),
                Thread.currentThread().getName());
        if (isBrowserPageRequest(request)) {
            response.sendRedirect("/login.html");
            return;
        }
        response.setHeader("Cache-Control", "no-store");
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        writeJson(objectMapper, response, Map.of(
                "error", "Unauthorized",
                "message", "Authentication is required"));
    }

    private void accessDenied(
            HttpServletRequest request,
            HttpServletResponse response,
            ObjectMapper objectMapper) throws IOException {
        LOGGER.warn("securityEvent=ACCESS_DENIED path={} thread={}",
                safeLog(request.getRequestURI()),
                Thread.currentThread().getName());
        if (!request.getRequestURI().startsWith("/api/")) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
            response.setContentType(MediaType.TEXT_HTML_VALUE);
            return;
        }
        response.setHeader("Cache-Control", "no-store");
        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        writeJson(objectMapper, response, Map.of(
                "error", "Forbidden",
                "message", "The authenticated role is not permitted to access this resource"));
    }

    private boolean isBrowserPageRequest(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        String uri = request.getRequestURI();
        return !uri.startsWith("/login.html")
                && (accept == null || accept.contains("text/html"))
                && !uri.startsWith("/api/");
    }

    private String safeLog(String value) {
        if (value == null) return "null";
        return value.replace("\\", "\\\\")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
    }

    private void writeJson(
            ObjectMapper objectMapper,
            HttpServletResponse response,
            Object value) throws IOException {
        objectMapper.writeValue(response.getOutputStream(), value);
    }
}

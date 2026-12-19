package com.freshbite.account;

import java.util.List;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Adapts {@link CustomerLoginService#check} to Spring Security (research.md R3). Built in
 * SecurityConfig for the site chain only, never a bean, so it can never join the staff login.
 */
public class CustomerAuthenticationProvider implements AuthenticationProvider {

    private final CustomerLoginService loginService;

    public CustomerAuthenticationProvider(CustomerLoginService loginService) {
        this.loginService = loginService;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        String email = authentication.getName();
        Object credentials = authentication.getCredentials();
        String password = credentials == null ? null : credentials.toString();
        CustomerLoginService.Result result = loginService.check(email, password);
        if (result instanceof CustomerLoginService.Result.Success success) {
            return UsernamePasswordAuthenticationToken.authenticated(CustomerPrincipal.of(success.account()), null,
                    List.of(new SimpleGrantedAuthority(CustomerPrincipal.ROLE)));
        }
        if (result == CustomerLoginService.Result.LOCKED) {
            throw new LockedException("Locked");
        }
        throw new BadCredentialsException("Wrong");
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}

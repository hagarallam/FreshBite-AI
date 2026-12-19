package com.freshbite.account;

import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Logs a customer in from code, exactly as the login form does (research.md R4, R8): a new session
 * id (the cart moves with it), a {@link CustomerPrincipal} with {@code ROLE_CUSTOMER}, saved in the
 * session. Used after sign-up and after "Choose a new password".
 */
@Component
public class CustomerSessions {

    private final SecurityContextHolderStrategy holder = SecurityContextHolder.getContextHolderStrategy();
    private final SecurityContextRepository repository = new HttpSessionSecurityContextRepository();

    public void logIn(HttpServletRequest request, HttpServletResponse response, CustomerAccount account) {
        request.getSession(true);
        request.changeSessionId();
        UsernamePasswordAuthenticationToken login = UsernamePasswordAuthenticationToken.authenticated(
                CustomerPrincipal.of(account), null, List.of(new SimpleGrantedAuthority(CustomerPrincipal.ROLE)));
        SecurityContext context = holder.createEmptyContext();
        context.setAuthentication(login);
        holder.setContext(context);
        repository.saveContext(context, request, response);
    }
}

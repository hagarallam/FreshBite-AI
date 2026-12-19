package com.freshbite.admin;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.freshbite.common.UserMessages;

/**
 * Checks a staff login, asking {@link StaffLoginGuard} before and after the password check
 * (F5 FR-005, FR-006, FR-006a; research.md R2):
 * <ol>
 * <li>while locked, every login is refused before the password is even checked;</li>
 * <li>a wrong username and a wrong password are the same failure, and both are counted; the 5th in
 * a row already answers with the lock;</li>
 * <li>a correct login sets the count back to 0.</li>
 * </ol>
 * Logs never hold the typed username or password (PRI-3).
 */
@Component
public class StaffAuthenticationProvider implements AuthenticationProvider {

    private static final Logger log = LoggerFactory.getLogger(StaffAuthenticationProvider.class);

    private final DaoAuthenticationProvider passwordCheck;
    private final StaffLoginGuard guard;

    public StaffAuthenticationProvider(UserDetailsService staffUsers, PasswordEncoder passwordEncoder,
            StaffLoginGuard guard) {
        this.passwordCheck = new DaoAuthenticationProvider(staffUsers);
        this.passwordCheck.setPasswordEncoder(passwordEncoder);
        this.guard = guard;
    }

    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {
        if (guard.isLocked()) {
            log.info("Staff login refused: the login is locked");
            throw new LockedException(UserMessages.STAFF_LOGIN_LOCKED);
        }
        try {
            Authentication result = passwordCheck.authenticate(authentication);
            guard.recordSuccess();
            log.info("Staff login succeeded");
            return result;
        } catch (BadCredentialsException | IllegalArgumentException wrong) {
            // IllegalArgumentException: a password longer than bcrypt can read is simply wrong.
            log.info("Staff login failed");
            if (guard.recordFailure()) {
                throw new LockedException(UserMessages.STAFF_LOGIN_LOCKED);
            }
            throw new BadCredentialsException(UserMessages.STAFF_LOGIN_WRONG);
        }
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}

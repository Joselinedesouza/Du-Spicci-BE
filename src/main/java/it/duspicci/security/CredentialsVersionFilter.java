package it.duspicci.security;

import it.duspicci.repository.UserRepository;

import jakarta.servlet.*;
import jakarta.servlet.http.*;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Una password recuperata rende inutilizzabili tutte le sessioni precedenti. */
public class CredentialsVersionFilter extends OncePerRequestFilter {
    private final UserRepository users;

    public CredentialsVersionFilter(UserRepository users) {
        this.users = users;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.getPrincipal() instanceof SpicciPrincipal principal) {
            var currentVersion = users.findCredentialsVersion(principal.getId());
            if (currentVersion.isEmpty()
                    || currentVersion.get() != principal.getCredentialsVersion()) {
                SecurityContextHolder.clearContext();
                var session = request.getSession(false);
                if (session != null) session.invalidate();
            }
        }
        chain.doFilter(request, response);
    }
}

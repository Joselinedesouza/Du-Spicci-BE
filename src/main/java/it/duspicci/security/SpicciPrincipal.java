package it.duspicci.security;

import it.duspicci.entity.AppUser;

import org.springframework.security.core.*;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.*;

public class SpicciPrincipal implements UserDetails, CredentialsContainer {
    private final UUID id;
    private final String email;
    private String password;
    private final String role;
    private final long credentialsVersion;

    public SpicciPrincipal(AppUser user) {
        this.id = user.getId();
        this.email = user.getEmail();
        this.password = user.getPasswordHash();
        this.role = user.getRole().name();
        this.credentialsVersion = user.getCredentialsVersion();
    }

    public UUID getId() {
        return id;
    }

    public long getCredentialsVersion() {
        return credentialsVersion;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public void eraseCredentials() {
        password = null;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }
}

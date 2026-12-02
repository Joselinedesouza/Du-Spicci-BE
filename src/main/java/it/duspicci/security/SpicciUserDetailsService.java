package it.duspicci.security;

import it.duspicci.repository.UserRepository;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;
import java.util.Locale;

@Service
public class SpicciUserDetailsService implements UserDetailsService {
    private final UserRepository users;
    public SpicciUserDetailsService(UserRepository users) { this.users = users; }
    @Override public UserDetails loadUserByUsername(String email) {
        return users.findByEmail(email.trim().toLowerCase(Locale.ROOT))
            .map(SpicciPrincipal::new).orElseThrow(() -> new UsernameNotFoundException("Credenziali non valide."));
    }
}

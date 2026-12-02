package it.duspicci.service;

import it.duspicci.dto.AuthDtos.*;
import it.duspicci.entity.AppUser;
import it.duspicci.exception.ApiException;
import it.duspicci.repository.UserRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final CategoryService categories;

    public AuthService(UserRepository users, PasswordEncoder encoder, CategoryService categories) {
        this.users = users;
        this.encoder = encoder;
        this.categories = categories;
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        var email = request.email().trim().toLowerCase(Locale.ROOT);
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "La password deve occupare al massimo 72 byte UTF-8.");
        if (users.existsByEmail(email))
            throw new ApiException(HttpStatus.CONFLICT, "Email già registrata.");
        var user = new AppUser();
        user.setEmail(email);
        user.setDisplayName(request.displayName().trim());
        user.setNickname(
                request.nickname() == null
                        ? "spicci_" + UUID.randomUUID().toString().replace("-", "")
                        : request.nickname().toLowerCase(Locale.ROOT));
        if (users.findByNickname(user.getNickname()).isPresent())
            throw new ApiException(HttpStatus.CONFLICT, "Questo nickname è già utilizzato.");
        user.setPasswordHash(encoder.encode(request.password()));
        users.saveAndFlush(user);
        categories.createExample(user.getId());
        return UserResponse.from(user);
    }

    @Transactional(readOnly = true)
    public UserResponse profile(UUID id) {
        return UserResponse.from(
                users.findById(id)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                HttpStatus.UNAUTHORIZED, "Sessione non valida.")));
    }

    @Transactional
    public UserResponse updateNickname(UUID id, NicknameRequest request) {
        var user =
                users.findForUpdate(id)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                HttpStatus.UNAUTHORIZED, "Sessione non valida."));
        String nickname = request.nickname().toLowerCase(Locale.ROOT);
        if (users.existsByNicknameAndIdNot(nickname, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "Questo nickname è già utilizzato.");
        }
        user.setNickname(nickname);
        return UserResponse.from(users.saveAndFlush(user));
    }
}

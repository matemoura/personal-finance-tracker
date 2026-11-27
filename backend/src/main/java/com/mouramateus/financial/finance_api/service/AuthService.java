package com.mouramateus.financial.finance_api.service;

import com.mouramateus.financial.finance_api.security.JwtService;
import com.mouramateus.financial.finance_api.security.LoginAttemptService;
import com.mouramateus.financial.finance_api.dto.AuthResponse;
import com.mouramateus.financial.finance_api.dto.LoginRequest;
import com.mouramateus.financial.finance_api.dto.RegisterRequest;
import com.mouramateus.financial.finance_api.entity.User;
import com.mouramateus.financial.finance_api.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginAttemptService loginAttemptService;

    private volatile String dummyHash;

    private String dummyHash() {
        String hash = dummyHash;
        if (hash == null) {
            hash = passwordEncoder.encode(UUID.randomUUID().toString());
            dummyHash = hash;
        }
        return hash;
    }

    public AuthResponse register( RegisterRequest request ) {
        if (userRepository.existsByEmail(request.email())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Email already exists");
        }

        User user = User.builder()
                .name(request.name())
                .email(request.email())
                .password(passwordEncoder.encode(request.password()))
                .build();

        userRepository.save(user);

        String token = jwtService.generateToken(user.getEmail());

        return new AuthResponse(token, user.getName(), user.getPhotoUrl());
    }

    public AuthResponse login( LoginRequest request ) {
        if (loginAttemptService.isLocked(request.email())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Muitas tentativas de login para esta conta. Tente novamente em alguns minutos.");
        }

        Optional<User> found = userRepository.findByEmail(request.email());
        if (found.isEmpty()) {
            // Gasta o mesmo tempo de um bcrypt de verdade: sem isso, e-mail
            // inexistente responde bem mais rápido e revela quem tem conta.
            passwordEncoder.matches(request.password(), dummyHash());
            loginAttemptService.registerFailure(request.email());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        User user = found.get();

        if (!passwordEncoder.matches(request.password(), user.getPassword())) {
            loginAttemptService.registerFailure(request.email());
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }

        loginAttemptService.registerSuccess(request.email());

        String token = jwtService.generateToken(user.getEmail());

        return new AuthResponse(token, user.getName(), user.getPhotoUrl());
    }
}

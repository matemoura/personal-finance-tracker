package com.mouramateus.financial.finance_api.controller;

import com.mouramateus.financial.finance_api.dto.AuthResponse;
import com.mouramateus.financial.finance_api.dto.ForgotPasswordRequest;
import com.mouramateus.financial.finance_api.dto.LoginRequest;
import com.mouramateus.financial.finance_api.dto.RegisterRequest;
import com.mouramateus.financial.finance_api.dto.ResetPasswordRequest;
import com.mouramateus.financial.finance_api.service.AuthService;
import com.mouramateus.financial.finance_api.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserService userService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@RequestBody @Valid RegisterRequest request) {
        return authService.register(request);
    }

    @PostMapping("/login")
    public AuthResponse login(@RequestBody @Valid LoginRequest request) {
        return authService.login(request);
    }

    // Resposta idêntica exista o e-mail ou não — não vira oráculo de enumeração.
    @PostMapping("/forgot-password")
    public ResponseEntity<String> forgotPassword(@RequestBody @Valid ForgotPasswordRequest request) {
        userService.forgotPassword(request.email());
        return ResponseEntity.ok("Se o e-mail estiver cadastrado, enviaremos as instruções de recuperação.");
    }

    // O token vem no corpo (preferido). A query string continua aceita só para
    // links/clientes antigos durante a transição.
    @PostMapping("/reset-password")
    public ResponseEntity<String> resetPassword(
            @RequestParam(required = false) String token,
            @RequestBody @Valid ResetPasswordRequest request) {
        String effectiveToken = (request.token() != null && !request.token().isBlank()) ? request.token() : token;
        if (effectiveToken == null || effectiveToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token inválido");
        }
        userService.resetPassword(effectiveToken, request.newPassword());
        return ResponseEntity.ok("Senha redefinida com sucesso.");
    }
}

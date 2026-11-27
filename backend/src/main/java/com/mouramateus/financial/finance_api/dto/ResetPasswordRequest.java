package com.mouramateus.financial.finance_api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// A política de senha é a mesma do cadastro (RegisterRequest) — antes o reset
// aceitava qualquer string, contornando a regra que só existia no frontend.
public record ResetPasswordRequest(
        // Opcional no corpo só por compatibilidade com o link antigo (?token=...).
        String token,
        @NotBlank
        @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)(?=.*[@$!%*#?&])[A-Za-z\\d@$!%*#?&]{8,}$",
                message = "A senha deve conter letra, número e caractere especial")
        String newPassword
) {}

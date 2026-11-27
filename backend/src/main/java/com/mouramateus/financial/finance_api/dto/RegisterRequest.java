package com.mouramateus.financial.finance_api.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest (
        // Limites alinhados às colunas (users.name 100, users.email 150) — sem isso um
        // valor maior estoura no banco e o erro SQL volta pro cliente.
        @NotBlank @Size(max = 100) String name,
        @NotBlank @Email @Size(max = 150) String email,
        // 72 = limite de bytes do bcrypt (acima disso o resto seria ignorado em silêncio).
        @NotBlank
        @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d)(?=.*[@$!%*#?&])[A-Za-z\\d@$!%*#?&]{8,}$",
                message = "A senha deve conter letra, número e caractere especial")
        String password,
        String photoUrl
){}

package com.mouramateus.financial.finance_api.controller;

import com.mouramateus.financial.finance_api.dto.AuthResponse;
import com.mouramateus.financial.finance_api.dto.ChangePasswordRequest;
import com.mouramateus.financial.finance_api.dto.RegisterRequest;
import com.mouramateus.financial.finance_api.entity.User;
import com.mouramateus.financial.finance_api.repository.UserRepository;
import com.mouramateus.financial.finance_api.security.JwtService;
import com.mouramateus.financial.finance_api.service.SupabaseStorageService;
import com.mouramateus.financial.finance_api.service.UserService;
import com.mouramateus.financial.finance_api.util.ImageSniffer;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.UUID;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final SupabaseStorageService supabaseStorageService;

    private static final long MAX_PHOTO_BYTES = 2L * 1024 * 1024;

    // Endpoint leve para o frontend verificar periodicamente se o token ainda é
    // válido e o servidor está de pé, sem depender de o usuário navegar para
    // outra tela. Chegar até aqui já prova que o JwtAuthenticationFilter aceitou
    // o token — não há necessidade de consultar o banco.
    @GetMapping("/me")
    public ResponseEntity<Void> me() {
        return ResponseEntity.noContent().build();
    }

    @PostMapping
    public ResponseEntity<AuthResponse> create(@RequestBody @Valid RegisterRequest request) {
        User newUser = userService.create(request);

        String token = jwtService.generateToken(newUser);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new AuthResponse(token, newUser.getName(), newUser.getPhotoUrl()));
    }

    @PostMapping("/upload-photo")
    public ResponseEntity<String> uploadPhoto(@RequestParam("file") MultipartFile file, Authentication authentication) {
        try {
            String email = authentication.getName();

            User user = userRepository.findByEmail(email)
                    .orElseThrow(() -> new RuntimeException("Usuário não encontrado"));

            byte[] content = file.getBytes();

            if (content.length == 0 || content.length > MAX_PHOTO_BYTES) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A foto deve ter até 2 MB.");
            }

            // Formato decidido pelos bytes, não pelo Content-Type/nome do cliente.
            ImageSniffer.ImageType type = ImageSniffer.detect(content)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Formato não suportado. Envie uma imagem JPG, PNG, WEBP ou GIF."));

            // Nome gerado no servidor: nada do que o cliente mandou entra na URL.
            String fileName = user.getId() + "_" + UUID.randomUUID() + "." + type.extension();
            String oldPhotoUrl = user.getPhotoUrl();

            String fileUrl = supabaseStorageService.uploadFile(content, type.contentType(), fileName);

            user.setPhotoUrl(fileUrl);
            userRepository.save(user);

            supabaseStorageService.deleteByPublicUrl(oldPhotoUrl);

            return ResponseEntity.ok(fileUrl);
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Erro ao salvar foto.");
        }
    }

    @PatchMapping("/change-password")
    public ResponseEntity<Void> changePassword(@RequestBody @Valid ChangePasswordRequest request, Authentication authentication) {
        String email = authentication.getName();
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new RuntimeException("Usuário não encontrado"));

        userService.changePassword(user.getId(), request);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/photo")
    public ResponseEntity<Void> removePhoto(Authentication authentication) {
        String email = authentication.getName();
        userService.removePhoto(email);
        return ResponseEntity.ok().build();
    }
}

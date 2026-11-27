package com.mouramateus.financial.finance_api.service;

import com.mouramateus.financial.finance_api.entity.User;
import com.mouramateus.financial.finance_api.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private EmailService emailService;

    @InjectMocks private UserService userService;

    @Test
    void forgotPassword_withUnknownEmail_doesNothingAndDoesNotThrow() {
        when(userRepository.findByEmail("ghost@test.com")).thenReturn(Optional.empty());

        userService.forgotPassword("ghost@test.com");

        verify(userRepository, never()).save(any());
        verify(emailService, never()).sendResetToken(anyString(), anyString());
    }

    @Test
    void forgotPassword_storesOnlyTheHashOfTheTokenSentByEmail() {
        User user = User.builder().email("a@test.com").build();
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(user));

        userService.forgotPassword("a@test.com");

        ArgumentCaptor<String> emailedToken = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendResetToken(anyString(), emailedToken.capture());

        assertThat(user.getResetToken()).isNotEqualTo(emailedToken.getValue());
        assertThat(user.getResetToken()).hasSize(64).matches("[0-9a-f]{64}");
        assertThat(user.getResetTokenExpiry()).isAfter(LocalDateTime.now());
    }

    @Test
    void forgotPassword_whenMailFails_stillDoesNotLeakTheFailure() {
        User user = User.builder().email("a@test.com").build();
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(user));
        doThrow(new RuntimeException("smtp down")).when(emailService).sendResetToken(anyString(), anyString());

        userService.forgotPassword("a@test.com");
    }

    @Test
    void resetPassword_looksUpByHashNotByRawToken_andClearsIt() {
        User user = User.builder().email("a@test.com").build();
        when(userRepository.findByEmail("a@test.com")).thenReturn(Optional.of(user));
        userService.forgotPassword("a@test.com");

        ArgumentCaptor<String> emailedToken = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendResetToken(anyString(), emailedToken.capture());
        String rawToken = emailedToken.getValue();

        when(userRepository.findByResetToken(user.getResetToken())).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("Nova@1234")).thenReturn("ENC");

        userService.resetPassword(rawToken, "Nova@1234");

        assertThat(user.getPassword()).isEqualTo("ENC");
        assertThat(user.getResetToken()).isNull();
        assertThat(user.getResetTokenExpiry()).isNull();
    }

    @Test
    void resetPassword_withRawTokenThatWasNeverIssued_isRejected() {
        when(userRepository.findByResetToken(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.resetPassword("whatever", "Nova@1234"))
                .hasMessageContaining("Token inválido");
    }

    @Test
    void resetPassword_withExpiredToken_isRejected() {
        User user = User.builder().resetToken("x").resetTokenExpiry(LocalDateTime.now().minusMinutes(1)).build();
        when(userRepository.findByResetToken(anyString())).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.resetPassword("whatever", "Nova@1234"))
                .hasMessageContaining("Token expirado");
        verify(passwordEncoder, never()).encode(anyString());
    }
}

package com.mouramateus.financial.finance_api.security;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

// Bloqueia tentativas de login por CONTA (e-mail), não por IP — o
// RateLimitFilter já limita por IP, mas isso sozinho não impede alguém de
// tentar várias senhas pro MESMO e-mail vindo de IPs diferentes.
@Component
public class LoginAttemptService {

    private static final int MAX_ATTEMPTS = 5;
    private static final long LOCKOUT_MILLIS = 15 * 60_000; // 15 minutos

    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    private static class Attempt {
        final AtomicInteger failures = new AtomicInteger();
        volatile long lockedUntilMillis = 0;
        volatile long lastFailureMillis = 0;
    }

    public boolean isLocked(String email) {
        Attempt attempt = attempts.get(normalize(email));
        return attempt != null && attempt.lockedUntilMillis > System.currentTimeMillis();
    }

    // "synchronized" é de propósito: login não é rota de alto volume (já
    // passa pelo RateLimitFilter antes disso), e serializar aqui evita bugs
    // sutis de concorrência num componente de segurança, sem custo real de
    // performance.
    public synchronized void registerFailure(String email) {
        String key = normalize(email);
        long now = System.currentTimeMillis();
        Attempt attempt = attempts.computeIfAbsent(key, k -> new Attempt());

        // Bloqueio anterior já expirou — começa a contagem do zero.
        if (attempt.lockedUntilMillis > 0 && attempt.lockedUntilMillis < now) {
            attempt.failures.set(0);
            attempt.lockedUntilMillis = 0;
        }

        // Falhas antigas (sem bloqueio) expiram: 4 erros espalhados por meses
        // não devem somar com um 5º erro hoje e travar a conta.
        if (attempt.lockedUntilMillis == 0
                && attempt.lastFailureMillis > 0
                && now - attempt.lastFailureMillis >= LOCKOUT_MILLIS) {
            attempt.failures.set(0);
        }

        attempt.lastFailureMillis = now;
        if (attempt.failures.incrementAndGet() >= MAX_ATTEMPTS) {
            attempt.lockedUntilMillis = now + LOCKOUT_MILLIS;
        }

        // Evita crescimento sem limite do mapa em cenários de muitos e-mails
        // distintos. Remove bloqueios já vencidos E contagens paradas há mais de
        // uma janela — antes só os bloqueados eram limpos, então e-mails com 1 a
        // 4 falhas ficavam na memória para sempre.
        if (attempts.size() > 10_000) {
            attempts.entrySet().removeIf(e -> {
                Attempt a = e.getValue();
                boolean lockExpired = a.lockedUntilMillis > 0 && a.lockedUntilMillis < now;
                boolean staleCount = a.lockedUntilMillis == 0 && now - a.lastFailureMillis >= LOCKOUT_MILLIS;
                return lockExpired || staleCount;
            });
        }
    }

    public void registerSuccess(String email) {
        attempts.remove(normalize(email));
    }

    private String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }
}

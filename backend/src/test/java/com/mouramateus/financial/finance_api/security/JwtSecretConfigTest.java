package com.mouramateus.financial.finance_api.security;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.PropertyPlaceholderAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// Carrega o application.yml REAL (só com o JwtService) para garantir que o segredo
// do JWT não volta a ter um valor padrão silencioso em produção.
class JwtSecretConfigTest {

    // PropertyPlaceholderAutoConfiguration = o resolvedor ESTRITO de ${...} que um app
    // Spring Boot real registra; sem ele o runner deixaria "${JWT_SECRET}" passar como texto.
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PropertyPlaceholderAutoConfiguration.class))
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(JwtService.class);

    @Test
    void withoutJwtSecret_theApplicationRefusesToStart() {
        assumeTrue(System.getenv("JWT_SECRET") == null, "JWT_SECRET definido no ambiente desta máquina");

        runner.run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .hasMessageContaining("JWT_SECRET");
        });
    }

    @Test
    void withLocalProfile_devSecretIsAvailableAndSignsAndVerifiesTokens() {
        runner.withPropertyValues("spring.profiles.active=local").run(context -> {
            assertThat(context).hasNotFailed();
            JwtService jwt = context.getBean(JwtService.class);
            String token = jwt.generateToken("dev@test.com");
            assertThat(jwt.isTokenValid(token)).isTrue();
            assertThat(jwt.extractSubject(token)).isEqualTo("dev@test.com");
        });
    }

    @Test
    void aTokenSignedWithTheKnownDevSecretIsRejectedByAServerUsingAnotherSecret() {
        String prod = "UFJPRC1TRUNSRVQtQUxFQVRPUklPLTAxMjM0NTY3ODktQUJDREVGR0hJSktMTU4=";

        runner.withPropertyValues("spring.profiles.active=local").run(devCtx -> {
            String forged = devCtx.getBean(JwtService.class).generateToken("victim@test.com");

            runner.withPropertyValues("app.jwt-secret=" + prod).run(prodCtx ->
                    assertThat(prodCtx.getBean(JwtService.class).isTokenValid(forged)).isFalse());
        });
    }
}

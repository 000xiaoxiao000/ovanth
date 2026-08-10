package com.ovanth.service.security;

import com.ovanth.service.config.PlatformProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class SecretProtectorTest {

    @Test
    void usesRuntimeEncryptionKeyForInMemoryH2() {
        PlatformProperties properties = new PlatformProperties();
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:h2:mem:ovanth");
        SecretProtector protector = new SecretProtector(properties, environment);

        String encrypted = protector.encrypt("secret-api-key");

        assertThat(encrypted).isNotEqualTo("secret-api-key");
        assertThat(protector.decrypt(encrypted)).isEqualTo("secret-api-key");
    }

    @Test
    void requiresConfiguredEncryptionKeyForPersistentDatabase() {
        PlatformProperties properties = new PlatformProperties();
        MockEnvironment environment = new MockEnvironment()
                .withProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/ovanth");
        SecretProtector protector = new SecretProtector(properties, environment);

        assertThatIllegalStateException()
                .isThrownBy(() -> protector.encrypt("secret-api-key"))
                .withMessage("unable to encrypt provider secret")
                .withCauseInstanceOf(IllegalStateException.class)
                .havingCause()
                .withMessage("OVANTH_ENCRYPTION_KEY is required for provider secrets");
    }
}

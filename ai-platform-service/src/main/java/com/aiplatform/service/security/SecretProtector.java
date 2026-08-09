package com.aiplatform.service.security;

import com.aiplatform.service.config.PlatformProperties;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

@Component
public class SecretProtector {

    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final String DATASOURCE_URL_PROPERTY = "spring.datasource.url";
    private final PlatformProperties properties;
    private final Environment environment;
    private final SecureRandom random = new SecureRandom();
    private final String runtimeEncryptionKey = generateRuntimeEncryptionKey();

    public SecretProtector(PlatformProperties properties, Environment environment) {
        this.properties = properties;
        this.environment = environment;
    }

    public String encrypt(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            byte[] iv = new byte[12];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
            byte[] result = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, result, 0, iv.length);
            System.arraycopy(encrypted, 0, result, iv.length, encrypted.length);
            return Base64.getEncoder().encodeToString(result);
        } catch (Exception e) {
            throw new IllegalStateException("unable to encrypt provider secret", e);
        }
    }

    public String decrypt(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            byte[] input = Base64.getDecoder().decode(value);
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, key(),
                    new GCMParameterSpec(128, java.util.Arrays.copyOf(input, 12)));
            return new String(cipher.doFinal(java.util.Arrays.copyOfRange(input, 12, input.length)),
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("unable to decrypt provider secret", e);
        }
    }

    private SecretKeySpec key() throws Exception {
        String encryptionKey = properties.getEncryptionKey();
        if (!StringUtils.hasText(encryptionKey)) {
            encryptionKey = runtimeEncryptionKey();
        }
        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest(encryptionKey.getBytes(StandardCharsets.UTF_8));
        return new SecretKeySpec(digest, "AES");
    }

    private String runtimeEncryptionKey() {
        String datasourceUrl = environment.getProperty(DATASOURCE_URL_PROPERTY, "");
        if (datasourceUrl.startsWith("jdbc:h2:mem:")) {
            return runtimeEncryptionKey;
        }
        throw new IllegalStateException("AI_PLATFORM_ENCRYPTION_KEY is required for provider secrets");
    }

    private static String generateRuntimeEncryptionKey() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

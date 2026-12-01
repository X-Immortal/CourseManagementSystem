package edu.course.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.RSAKey;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;

class JwtKeyTest {
    @Test
    void fallbackGeneratesEphemeral2048BitRsaKeyWhenUnconfigured() throws Exception {
        var config = new SecurityConfiguration();
        var loader = new DefaultResourceLoader();

        RSAKey key = config.signingKey("", loader);
        assertThat(key.toRSAPublicKey().getModulus().bitLength()).isEqualTo(2048);
        assertThat(key.getKeyID()).isNotBlank();

        var encoder = config.encoder(key);
        var decoder = config.decoder(key);
        var now = Instant.now();
        var claims =
                JwtClaimsSet.builder()
                        .issuer("course-management")
                        .subject("42")
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(300))
                        .claim("role", "STUDENT")
                        .build();

        String token = encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
        var decoded = decoder.decode(token);
        assertThat(decoded.getSubject()).isEqualTo("42");
        assertThat(decoded.getClaimAsString("role")).isEqualTo("STUDENT");
    }

    @Test
    void externalPkcs8PemProducesDeterministicKeyAndVerifiesAcrossInstances(@TempDir Path tempDir)
            throws Exception {
        String pem = generatePkcs8Pem();
        var loader = new DefaultResourceLoader();

        var firstConfig = new SecurityConfiguration();
        var secondConfig = new SecurityConfiguration();

        RSAKey firstKey = firstConfig.signingKey(pem, loader);
        Path pemFile = tempDir.resolve("jwt-private.pem");
        Files.writeString(pemFile, pem, StandardCharsets.UTF_8);
        RSAKey secondKey = secondConfig.signingKey("file:" + pemFile.toAbsolutePath(), loader);

        assertThat(firstKey.getKeyID()).isEqualTo(secondKey.getKeyID());
        assertThat(firstKey.toRSAPublicKey()).isEqualTo(secondKey.toRSAPublicKey());

        var now = Instant.now();
        var claims =
                JwtClaimsSet.builder()
                        .issuer("course-management")
                        .subject("99")
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(300))
                        .claim("role", "ADMIN")
                        .build();

        String token =
                firstConfig.encoder(firstKey).encode(JwtEncoderParameters.from(claims)).getTokenValue();
        var decoded = secondConfig.decoder(secondKey).decode(token);
        assertThat(decoded.getSubject()).isEqualTo("99");
        assertThat(decoded.getClaimAsString("role")).isEqualTo("ADMIN");
    }

    @Test
    void invalidPemIsRejectedExplicitly() {
        var config = new SecurityConfiguration();
        var loader = new DefaultResourceLoader();

        assertThatThrownBy(() -> config.signingKey("not-a-valid-pem", loader))
                .isInstanceOf(Exception.class);
    }

    private static String generatePkcs8Pem() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair = generator.generateKeyPair();
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(pair.getPrivate().getEncoded());
        return "-----BEGIN PRIVATE KEY-----\n" + base64 + "\n-----END PRIVATE KEY-----\n";
    }
}

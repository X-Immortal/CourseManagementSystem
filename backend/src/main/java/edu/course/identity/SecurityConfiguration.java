package edu.course.identity;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ResourceLoader;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.HexFormat;

@Configuration
class SecurityConfiguration {
    private static final Logger log = LoggerFactory.getLogger(SecurityConfiguration.class);

    @Bean
    RSAKey signingKey(
            @Value("${app.security.jwt.private-key:}") String privateKeySpec,
            ResourceLoader resources)
            throws Exception {
        if (privateKeySpec == null || privateKeySpec.isBlank()) {
            log.warn(
                    "app.security.jwt.private-key 未配置，将生成临时 2048 位 RSA 密钥（重启后已有 JWT 将失效）");
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            var pair = generator.generateKeyPair();
            return buildRsaKey((RSAPublicKey) pair.getPublic(), (RSAPrivateKey) pair.getPrivate());
        }
        String pem = loadPem(privateKeySpec.strip(), resources);
        RSAPrivateCrtKey privateKey = parsePkcs8PrivateKey(pem);
        var publicSpec = new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent());
        var publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(publicSpec);
        return buildRsaKey(publicKey, privateKey);
    }

    private static String loadPem(String spec, ResourceLoader resources) throws Exception {
        if (spec.startsWith("file:") || spec.startsWith("classpath:")) {
            var resource = resources.getResource(spec);
            return resource.getContentAsString(StandardCharsets.UTF_8);
        }
        return spec.replace("\\n", "\n");
    }

    private static RSAPrivateCrtKey parsePkcs8PrivateKey(String pem) throws Exception {
        String normalized =
                pem.replace("-----BEGIN PRIVATE KEY-----", "")
                        .replace("-----END PRIVATE KEY-----", "")
                        .replaceAll("\\s+", "");
        byte[] der = Base64.getDecoder().decode(normalized);
        var key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        if (!(key instanceof RSAPrivateCrtKey crtKey)) {
            throw new IllegalStateException("app.security.jwt.private-key 必须是包含 CRT 参数的 PKCS#8 RSA 私钥");
        }
        return crtKey;
    }

    private static RSAKey buildRsaKey(RSAPublicKey publicKey, RSAPrivateKey privateKey)
            throws Exception {
        byte[] fingerprint = MessageDigest.getInstance("SHA-256").digest(publicKey.getEncoded());
        String keyId = HexFormat.of().formatHex(fingerprint);
        return new RSAKey.Builder(publicKey).privateKey(privateKey).keyID(keyId).build();
    }

    @Bean
    JwtEncoder encoder(RSAKey key) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
    }

    JwtDecoder decoder(RSAKey key) throws Exception {
        return NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build();
    }

    @Bean
    JwtDecoder jwtDecoder(RSAKey key, TokenVersionValidator tokenVersionValidator)
            throws Exception {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(key.toRSAPublicKey()).build();
        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        JwtValidators.createDefault(), tokenVersionValidator));
        return decoder;
    }

    @Bean
    BCryptPasswordEncoder passwords() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        var authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("role");
        authorities.setAuthorityPrefix("ROLE_");
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(
                        a ->
                                a.requestMatchers(
                                                "/auth/*/password",
                                                "/auth/*/revoke-others")
                                        .authenticated()
                                        .requestMatchers(
                                                "/auth/**",
                                                "/school-sync/auth/**",
                                                "/school-sync/cas/**",
                                                "/actuator/health",
                                                "/v3/api-docs/**",
                                                "/v3/api-docs.yaml",
                                                "/swagger-ui/**",
                                                "/swagger-ui.html",
                                                "/error")
                                        .permitAll()
                                        .requestMatchers("/student/**")
                                        .hasRole("STUDENT")
                                        .requestMatchers("/teacher/**")
                                        .hasRole("TEACHER")
                                        .requestMatchers("/admin/**")
                                        .hasRole("ADMIN")
                                        .anyRequest()
                                        .authenticated())
                .oauth2ResourceServer(s -> s.jwt(j -> j.jwtAuthenticationConverter(converter)))
                .build();
    }
}

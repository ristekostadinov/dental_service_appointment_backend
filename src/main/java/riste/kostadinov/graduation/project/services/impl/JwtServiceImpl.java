package riste.kostadinov.graduation.project.services.impl;

import riste.kostadinov.graduation.project.configuration.JwtProperties;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.services.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.FileNotFoundException;
import java.io.InputStream;

import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.Instant;
import java.util.Date;

@Service
@Slf4j
public class JwtServiceImpl implements JwtService {


    private final JwtProperties jwtProperties;
    private final ResourceLoader resourceLoader;

    private PrivateKey privateKey;
    private PublicKey publicKey;

    public JwtServiceImpl(JwtProperties jwtProperties, ResourceLoader resourceLoader) {
        this.jwtProperties = jwtProperties;
        this.resourceLoader = resourceLoader;
    }

    @PostConstruct
    public void loadKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("JKS");
        Resource resource = resourceLoader.getResource("classpath:dental_gp.jks");
        if (!resource.exists()) {
            throw new FileNotFoundException("Keystore not found in classpath");
        }
            log.info("Keystore loaded successfully.");
        try (InputStream is = resource.getInputStream()) {
            keyStore.load(is, jwtProperties.getKeystorePassword().toCharArray());
            if (!keyStore.containsAlias(jwtProperties.getKeyAlias())) {
                throw new KeyStoreException("Key alias not found: " + jwtProperties.getKeyAlias());
            }
            privateKey = (PrivateKey) keyStore.getKey(jwtProperties.getKeyAlias(), jwtProperties.getKeyPassword().toCharArray());
            log.info("Private key loaded successfully.");

            publicKey = keyStore.getCertificate(jwtProperties.getKeyAlias()).getPublicKey();
            if (publicKey == null) {
                log.error("Public key is null for alias '{}'.", jwtProperties.getKeyAlias());
                throw new KeyStoreException("Public key is null for alias: " + jwtProperties.getKeyAlias());
            }
            log.info("Public key loaded successfully.");
        }
    }

    @Override
    public Long extractUserId(String token) {
        try {
            return Long.valueOf(extractAllClaims(token).getSubject());
        } catch (NumberFormatException e) {
            // Tokens issued before accounts were merged carry a username instead of an id.
            throw new JwtException("Token subject is not a user id");
        }
    }

    @Override
    public String generateToken(User user) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(user.getId().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusMillis(jwtProperties.getExpiration())))
                .signWith(privateKey)
                .compact();
    }

    private Claims extractAllClaims(String token){
        return Jwts.parser().verifyWith(publicKey).build().parseSignedClaims(token).getPayload();
    }
}

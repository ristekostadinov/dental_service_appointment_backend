package riste.kostadinov.graduation.project.services.impl;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.test.util.ReflectionTestUtils;
import riste.kostadinov.graduation.project.configuration.JwtProperties;

import java.security.PrivateKey;

import static org.junit.jupiter.api.Assertions.*;
import static riste.kostadinov.graduation.project.TestAccounts.user;

class JwtServiceImplTest {
    private final JwtProperties properties = new JwtProperties();
    private JwtServiceImpl service;

    @BeforeEach
    void setUp() throws Exception {
        var config = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));
        properties.setKeystorePassword(config.getProperty("jwt.keystorepassword"));
        properties.setKeyAlias(config.getProperty("jwt.keyalias"));
        properties.setKeyPassword(config.getProperty("jwt.keypassword"));
        properties.setExpiration(60_000);
        service = new JwtServiceImpl(properties, new DefaultResourceLoader());
        service.loadKey();
    }

    @Test
    void tokenCarriesTheUserId() {
        assertEquals(42L, service.extractUserId(service.generateToken(user(42))));
    }

    @Test
    void rejectsExpiredTokens() {
        properties.setExpiration(-1_000);
        String token = service.generateToken(user(42));
        assertThrows(ExpiredJwtException.class, () -> service.extractUserId(token));
    }

    @Test
    void rejectsTokensSignedWithAnotherKey() {
        String forged = Jwts.builder().subject("1").signWith(Jwts.SIG.RS256.keyPair().build().getPrivate()).compact();
        assertThrows(JwtException.class, () -> service.extractUserId(forged));
    }

    @Test
    void rejectsOldTokensThatCarryAUsername() {
        var key = (PrivateKey) ReflectionTestUtils.getField(service, "privateKey");
        String old = Jwts.builder().subject("super_admin").signWith(key).compact();
        assertThrows(JwtException.class, () -> service.extractUserId(old));
    }
}

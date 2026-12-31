package riste.kostadinov.graduation.project.services;

import riste.kostadinov.graduation.project.domains.User;

public interface JwtService {
    String generateToken(User user);

    /** The id of the user the token was issued to. Throws JwtException if the token is invalid or expired. */
    Long extractUserId(String token);
}

package com.selfpilot.server.common.security;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.selfpilot.server.common.config.SelfPilotProperties;
import com.selfpilot.server.common.exception.BusinessException;
import com.selfpilot.server.module.user.entity.UserEntity;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenProvider {

    private final SelfPilotProperties properties;

    public JwtTokenProvider(SelfPilotProperties properties) {
        this.properties = properties;
    }

    public String createToken(UserEntity user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(Duration.ofHours(properties.jwt().expireHours()));
        return JWT.create()
                .withIssuer(properties.jwt().issuer())
                .withSubject(user.getId().toString())
                .withClaim("username", user.getUsername())
                .withIssuedAt(Date.from(now))
                .withExpiresAt(Date.from(expiresAt))
                .sign(algorithm());
    }

    public CurrentUser parse(String token) {
        try {
            JWTVerifier verifier = JWT.require(algorithm())
                    .withIssuer(properties.jwt().issuer())
                    .build();
            DecodedJWT decodedJWT = verifier.verify(token);
            return new CurrentUser(Long.valueOf(decodedJWT.getSubject()), decodedJWT.getClaim("username").asString());
        } catch (JWTVerificationException | IllegalArgumentException exception) {
            throw new BusinessException(401, "未登录或登录已过期");
        }
    }

    private Algorithm algorithm() {
        return Algorithm.HMAC256(properties.jwt().secret());
    }
}

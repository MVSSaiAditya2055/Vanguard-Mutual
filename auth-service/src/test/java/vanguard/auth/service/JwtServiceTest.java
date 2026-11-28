package vanguard.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.security.SignatureException;

class JwtServiceTest {

	private static final String SECRET = "VanguardMutualInsuranceSuperSecretSigningKey2026!";

	private JwtService jwtService;

	@BeforeEach
	void setUp() {
		jwtService = new JwtService();
		ReflectionTestUtils.setField(jwtService, "secret", SECRET);
		ReflectionTestUtils.setField(jwtService, "expirationMs", 86400000L);
	}

	@Test
	@DisplayName("Generates valid HS256 JWT carrying userId, username, and role claims")
	void generatesAndValidatesTokenWithExpectedClaims() {
		String token = jwtService.generateToken(7L, "holder1", "POLICYHOLDER");

		Claims claims = jwtService.validateToken(token);
		assertThat(claims.getSubject()).isEqualTo("holder1");
		assertThat(((Number) claims.get("userId")).longValue()).isEqualTo(7L);
		assertThat(claims.get("username")).isEqualTo("holder1");
		assertThat(claims.get("role")).isEqualTo("POLICYHOLDER");
		assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());
	}

	@Test
	@DisplayName("Rejects expired JWTs with ExpiredJwtException")
	void rejectsExpiredToken() {
		ReflectionTestUtils.setField(jwtService, "expirationMs", -5000L);
		String expiredToken = jwtService.generateToken(1L, "admin1", "ADMIN");

		assertThatThrownBy(() -> jwtService.validateToken(expiredToken))
				.isInstanceOf(ExpiredJwtException.class);
	}

	@Test
	@DisplayName("Rejects tokens signed with a different secret key")
	void rejectsWrongSecretToken() {
		String token = jwtService.generateToken(1L, "admin1", "ADMIN");

		JwtService otherSecretService = new JwtService();
		ReflectionTestUtils.setField(otherSecretService, "secret", "DifferentSuperSecretSigningKeyForTesting2026!");
		ReflectionTestUtils.setField(otherSecretService, "expirationMs", 86400000L);

		assertThatThrownBy(() -> otherSecretService.validateToken(token))
				.isInstanceOf(SignatureException.class);
	}
}

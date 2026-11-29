package vanguard.claim.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Date;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.test.util.ReflectionTestUtils;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import vanguard.claim.service.JwtValidationService;

class SecurityConfigTest {

	private static final String SECRET = "VanguardMutualInsuranceSuperSecretSigningKey2026!";

	private JwtDecoder decoder;
	private JwtAuthenticationConverter authConverter;

	@BeforeEach
	void setUp() {
		JwtValidationService validationService = new JwtValidationService();
		ReflectionTestUtils.setField(validationService, "secret", SECRET);

		SecurityConfig securityConfig = new SecurityConfig(validationService);
		decoder = securityConfig.decoder();
		authConverter = securityConfig.jwtAuthConverter();
	}

	@Test
	@DisplayName("Decodes valid JWT and maps role claim to ROLE_ authority")
	void decodesValidTokenAndExtractsRole() {
		String token = signToken(SECRET, 3L, "adjuster1", "ADJUSTER", System.currentTimeMillis() + 60_000);

		Jwt jwt = decoder.decode(token);
		AbstractAuthenticationToken auth = authConverter.convert(jwt);

		assertThat(((Number) jwt.getClaim("userId")).longValue()).isEqualTo(3L);
		assertThat(auth).isNotNull();
		assertThat(auth.getName()).isEqualTo("adjuster1");
		assertThat(auth.getAuthorities())
				.extracting("authority")
				.containsExactly("ROLE_ADJUSTER");
	}

	@Test
	@DisplayName("Wraps expired or malformed JWT in BadJwtException for 401 response")
	void throwsBadJwtExceptionOnInvalidOrExpiredToken() {
		String expired = signToken(SECRET, 1L, "admin1", "ADMIN", System.currentTimeMillis() - 10_000);

		assertThatThrownBy(() -> decoder.decode(expired)).isInstanceOf(BadJwtException.class);
		assertThatThrownBy(() -> decoder.decode("bad-token")).isInstanceOf(BadJwtException.class);
	}

	private String signToken(String secret, Long userId, String username, String role, long expirationMillis) {
		return Jwts.builder()
				.claims(Map.of("userId", userId, "username", username, "role", role))
				.subject(username)
				.issuedAt(new Date(System.currentTimeMillis() - 20_000))
				.expiration(new Date(expirationMillis))
				.signWith(Keys.hmacShaKeyFor(secret.getBytes()))
				.compact();
	}
}

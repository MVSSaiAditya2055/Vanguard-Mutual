package vanguard.policy.config;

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
import vanguard.policy.service.JwtValidationService;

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
		String token = signToken(SECRET, 2L, "holder1", "POLICYHOLDER", System.currentTimeMillis() + 60_000);

		Jwt jwt = decoder.decode(token);
		AbstractAuthenticationToken auth = authConverter.convert(jwt);

		assertThat(((Number) jwt.getClaim("userId")).longValue()).isEqualTo(2L);
		assertThat(auth).isNotNull();
		assertThat(auth.getName()).isEqualTo("holder1");
		assertThat(auth.getAuthorities())
				.extracting("authority")
				.containsExactly("ROLE_POLICYHOLDER");
	}

	@Test
	@DisplayName("Wraps expired JWT in BadJwtException so Spring Security returns 401")
	void throwsBadJwtExceptionForExpiredToken() {
		String expired = signToken(SECRET, 1L, "admin1", "ADMIN", System.currentTimeMillis() - 10_000);

		assertThatThrownBy(() -> decoder.decode(expired))
				.isInstanceOf(BadJwtException.class);
	}

	@Test
	@DisplayName("Wraps wrong-secret or malformed JWT in BadJwtException")
	void throwsBadJwtExceptionForInvalidSignatureOrMalformedToken() {
		String wrongSecret = signToken("AnotherSuperSecretSigningKeyForTesting2026!", 1L, "admin1", "ADMIN",
				System.currentTimeMillis() + 60_000);

		assertThatThrownBy(() -> decoder.decode(wrongSecret)).isInstanceOf(BadJwtException.class);
		assertThatThrownBy(() -> decoder.decode("not.a.valid.jwt")).isInstanceOf(BadJwtException.class);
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

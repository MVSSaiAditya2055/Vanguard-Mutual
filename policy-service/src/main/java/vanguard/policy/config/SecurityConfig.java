package vanguard.policy.config;

import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import vanguard.policy.service.JwtValidationService;

@Configuration
public class SecurityConfig {

	private final JwtValidationService jwtValidationService;

	public SecurityConfig(JwtValidationService jwtValidationService) {
		this.jwtValidationService = jwtValidationService;
	}

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http.csrf(csrf -> csrf.disable())
			.cors(cors -> cors.configurationSource(corsConfigurationSource()))
			.authorizeHttpRequests(auth -> auth
					.requestMatchers(HttpMethod.GET, "/policies/**")
					.authenticated()

					.requestMatchers(HttpMethod.POST, "/policies/**")
					.hasAnyRole("ADMIN", "ADJUSTER")

					.requestMatchers(HttpMethod.PUT, "/policies/**")
					.hasAnyRole("ADMIN", "ADJUSTER")

					.requestMatchers(HttpMethod.DELETE, "/policies/**")
					.hasRole("ADMIN")

					.anyRequest().authenticated()
			).oauth2ResourceServer(oauth -> oauth
					.jwt(jwt -> jwt.decoder(decoder()).jwtAuthenticationConverter(jwtAuthConverter()))
			);

		return http.build();
	}

	// Dev-permissive CORS: allows any origin/method/header, no cookies.
	// Replace allowedOriginPatterns with your real frontend origin(s)
	// before a production deployment.
	@Bean
	CorsConfigurationSource corsConfigurationSource() {
		CorsConfiguration config = new CorsConfiguration();
		config.setAllowedOriginPatterns(List.of("*"));
		config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
		config.setAllowedHeaders(List.of("*"));
		config.setAllowCredentials(false);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", config);
		return source;
	}

	@Bean
	JwtDecoder decoder() {
		return token -> {
			try {
				Claims claims = jwtValidationService.validateToken(token);
				return new Jwt(
						token,
						claims.getIssuedAt().toInstant(),
						claims.getExpiration().toInstant(),
						Map.of("alg", "HS256"),
						claims
				);
			} catch (JwtException | IllegalArgumentException e) {
				throw new BadJwtException("Invalid or expired JWT token", e);
			}
		};
	}

	@Bean
	JwtAuthenticationConverter jwtAuthConverter() {
		JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
		authoritiesConverter.setAuthoritiesClaimName("role");
		authoritiesConverter.setAuthorityPrefix("ROLE_");

		JwtAuthenticationConverter authConverter = new JwtAuthenticationConverter();
		authConverter.setPrincipalClaimName("username");
		authConverter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);

		return authConverter;
	}
}

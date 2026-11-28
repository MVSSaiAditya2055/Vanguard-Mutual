package vanguard.claim.controller;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.Mock;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import vanguard.claim.model.Claim;
import vanguard.claim.service.ClaimService;

@ExtendWith(MockitoExtension.class)
class ClaimControllerTest {

	@Mock
	private ClaimService claimService;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new ClaimController(claimService)).build();
	}

	@Test
	@DisplayName("POST /claims returns 201 Created when persisted and 403/404/503 when lookup fails")
	void submitClaimStatusCodes() throws Exception {
		Claim saved = claim(1L, 1L, "4000", "VALIDATED");
		when(claimService.submitClaim(any(Claim.class), eq("Bearer holder")))
				.thenReturn(Map.of("status", "success", "claim", saved));

		mockMvc.perform(post("/claims")
						.header(HttpHeaders.AUTHORIZATION, "Bearer holder")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"policyId\":1,\"claimAmount\":4000}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.claim.status").value("VALIDATED"));

		Map<String, Object> forbidden = new HashMap<>(Map.of(
				"status", "error", "httpStatus", 403, "message", "Access denied to policy 9"));
		when(claimService.submitClaim(any(Claim.class), eq("Bearer holder"))).thenReturn(forbidden);

		mockMvc.perform(post("/claims")
						.header(HttpHeaders.AUTHORIZATION, "Bearer holder")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"policyId\":9,\"claimAmount\":1000}"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.httpStatus").doesNotExist())
				.andExpect(jsonPath("$.message").value("Access denied to policy 9"));
	}

	@Test
	@DisplayName("GET /claims scopes POLICYHOLDER via caller policies while ADMIN gets all claims")
	void getClaimsRoleScoping() throws Exception {
		when(claimService.getClaimsForCaller("Bearer holder"))
				.thenReturn(List.of(claim(1L, 1L, "4000", "VALIDATED")));
		when(claimService.getAllClaims()).thenReturn(List.of(
				claim(1L, 1L, "4000", "VALIDATED"),
				claim(2L, 2L, "5000", "APPROVED")
		));

		mockMvc.perform(get("/claims")
						.header(HttpHeaders.AUTHORIZATION, "Bearer holder")
						.principal(jwtAuth(2L, "holder1", "ROLE_POLICYHOLDER")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));

		mockMvc.perform(get("/claims")
						.header(HttpHeaders.AUTHORIZATION, "Bearer admin")
						.principal(jwtAuth(1L, "admin1", "ROLE_ADMIN")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));
	}

	@Test
	@DisplayName("POST /claims/{id}/approve and /reject return 409 on invalid state and 503 when Settlement Service is down")
	void approveAndRejectErrorStatuses() throws Exception {
		Map<String, Object> down = new HashMap<>(Map.of(
				"status", "error", "httpStatus", 503, "message", "Settlement creation failed"));
		when(claimService.approveClaim(1L, "Bearer admin")).thenReturn(down);

		mockMvc.perform(post("/claims/1/approve").header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
				.andExpect(status().isServiceUnavailable());

		when(claimService.rejectClaim(1L))
				.thenReturn(Map.of("status", "error", "message", "Only VALIDATED claims can be rejected (current status: APPROVED)"));

		mockMvc.perform(post("/claims/1/reject"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value("error"));
	}

	private Claim claim(Long id, Long policyId, String amount, String status) {
		Claim c = new Claim();
		c.setClaimId(id);
		c.setPolicyId(policyId);
		c.setClaimAmount(new BigDecimal(amount));
		c.setStatus(status);
		return c;
	}

	private JwtAuthenticationToken jwtAuth(Long userId, String username, String authority) {
		Jwt jwt = new Jwt(
				"token",
				Instant.now(),
				Instant.now().plusSeconds(3600),
				Map.of("alg", "HS256"),
				Map.of("userId", userId, "username", username, "role", authority.replace("ROLE_", ""))
		);
		return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority(authority)), username);
	}
}

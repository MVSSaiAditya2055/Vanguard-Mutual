package vanguard.policy.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import vanguard.policy.model.Policy;
import vanguard.policy.service.PolicyService;

@ExtendWith(MockitoExtension.class)
class PolicyControllerTest {

	@Mock
	private PolicyService policyService;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new PolicyController(policyService)).build();
	}

	@Test
	@DisplayName("POST /policies returns 201 Created for valid policy and 400 for invalid input")
	void createPolicyPositiveAndNegative() throws Exception {
		Policy saved = policy(1L, 2L, "10000", "ACTIVE");
		when(policyService.addPolicy(any(Policy.class))).thenReturn(saved);

		mockMvc.perform(post("/policies")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"userId\":2,\"coverageAmount\":10000,\"policyStatus\":\"ACTIVE\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.policyId").value(1));

		when(policyService.addPolicy(any(Policy.class)))
				.thenReturn(Map.of("status", "error", "message", "coverageAmount must be greater than 0"));

		mockMvc.perform(post("/policies")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"userId\":2,\"coverageAmount\":0}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value("error"));
	}

	@Test
	@DisplayName("GET /policies scopes POLICYHOLDER to their own policies while ADMIN sees all")
	void getAllPoliciesRoleScoping() throws Exception {
		when(policyService.getPoliciesByUserId(2L)).thenReturn(List.of(policy(1L, 2L, "10000", "ACTIVE")));
		when(policyService.getAllPolicies()).thenReturn(List.of(
				policy(1L, 2L, "10000", "ACTIVE"),
				policy(2L, 3L, "20000", "ACTIVE")
		));

		mockMvc.perform(get("/policies").principal(jwtAuth(2L, "holder1", "ROLE_POLICYHOLDER")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].userId").value(2));

		mockMvc.perform(get("/policies").principal(jwtAuth(1L, "admin1", "ROLE_ADMIN")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2));
	}

	@Test
	@DisplayName("GET /policies/{id} returns 403 when POLICYHOLDER requests another user's policy")
	void getPolicyByIdEnforcesOwnership() throws Exception {
		when(policyService.getPolicyById(1L)).thenReturn(policy(1L, 2L, "10000", "ACTIVE"));

		mockMvc.perform(get("/policies/1").principal(jwtAuth(2L, "holder1", "ROLE_POLICYHOLDER")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.policyId").value(1));

		mockMvc.perform(get("/policies/1").principal(jwtAuth(99L, "otherHolder", "ROLE_POLICYHOLDER")))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value("error"));
	}

	@Test
	@DisplayName("PUT /policies/{id} and DELETE /policies/{id} return 404 when policy is missing")
	void updateAndDeleteNotFound() throws Exception {
		when(policyService.updatePolicy(eq(55L), any(Policy.class)))
				.thenReturn(Map.of("status", "error", "message", "Policy 55 not found"));
		when(policyService.deletePolicy(55L))
				.thenReturn(Map.of("status", "error", "message", "Policy 55 not found"));

		mockMvc.perform(put("/policies/55")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"policyStatus\":\"CANCELLED\"}"))
				.andExpect(status().isNotFound());

		mockMvc.perform(delete("/policies/55"))
				.andExpect(status().isNotFound());
	}

	private Policy policy(Long id, Long userId, String coverage, String status) {
		Policy p = new Policy();
		p.setPolicyId(id);
		p.setUserId(userId);
		p.setCoverageAmount(new BigDecimal(coverage));
		p.setPolicyStatus(status);
		return p;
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

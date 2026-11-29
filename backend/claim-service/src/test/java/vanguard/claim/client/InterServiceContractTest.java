package vanguard.claim.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

class InterServiceContractTest {

	private MockRestServiceServer server;
	private PolicyClient policyClient;
	private SettlementClient settlementClient;

	@BeforeEach
	void setUp() {
		RestTemplate restTemplate = new RestTemplate();
		server = MockRestServiceServer.bindTo(restTemplate).build();
		policyClient = new PolicyClient(restTemplate);
		settlementClient = new SettlementClient(restTemplate);
	}

	@Test
	@DisplayName("PolicyClient forwards Bearer token to POLICY-SERVICE and returns policy JSON")
	void policyClientSuccessContract() {
		server.expect(requestTo("http://POLICY-SERVICE/policies/1"))
				.andExpect(method(HttpMethod.GET))
				.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer holder-jwt"))
				.andRespond(withSuccess(
						"{\"policyId\":1,\"userId\":2,\"coverageAmount\":10000,\"policyStatus\":\"ACTIVE\"}",
						MediaType.APPLICATION_JSON));

		Map<String, Object> policy = policyClient.getPolicy(1L, "Bearer holder-jwt");

		server.verify();
		assertThat(policy.get("policyStatus")).isEqualTo("ACTIVE");
		assertThat(((Number) policy.get("coverageAmount")).intValue()).isEqualTo(10000);
	}

	@Test
	@DisplayName("PolicyClient preserves 404 Not Found and 403 Forbidden instead of reporting unreachable")
	void policyClientDistinguishes404And403() {
		server.expect(requestTo("http://POLICY-SERVICE/policies/99"))
				.andExpect(method(HttpMethod.GET))
				.andRespond(withStatus(HttpStatus.NOT_FOUND)
						.contentType(MediaType.APPLICATION_JSON)
						.body("{\"status\":\"error\",\"message\":\"Policy 99 not found\"}"));

		Map<String, Object> notFound = policyClient.getPolicy(99L, "Bearer jwt");
		assertThat(notFound.get("httpStatus")).isEqualTo(404);
		assertThat(notFound.get("message")).isEqualTo("Policy 99 not found");

		server.reset();
		server.expect(requestTo("http://POLICY-SERVICE/policies/5"))
				.andExpect(method(HttpMethod.GET))
				.andRespond(withStatus(HttpStatus.FORBIDDEN));

		Map<String, Object> forbidden = policyClient.getPolicy(5L, "Bearer jwt");
		assertThat(forbidden.get("httpStatus")).isEqualTo(403);
		assertThat(forbidden.get("message")).isEqualTo("Access denied to policy 5");
		server.verify();
	}

	@Test
	@DisplayName("PolicyClient lists caller policies via GET http://POLICY-SERVICE/policies")
	void policyClientGetPoliciesContract() {
		server.expect(requestTo("http://POLICY-SERVICE/policies"))
				.andExpect(method(HttpMethod.GET))
				.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer holder-jwt"))
				.andRespond(withSuccess("[{\"policyId\":1,\"userId\":2}]", MediaType.APPLICATION_JSON));

		List<Map<String, Object>> policies = policyClient.getPolicies("Bearer holder-jwt");

		server.verify();
		assertThat(policies).hasSize(1);
		assertThat(((Number) policies.get(0).get("policyId")).longValue()).isEqualTo(1L);
	}

	@Test
	@DisplayName("SettlementClient sends claimId, approvedAmount, and PENDING status to SETTLEMENT-SERVICE")
	void settlementClientCreateContract() {
		server.expect(requestTo("http://SETTLEMENT-SERVICE/settlements"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer admin-jwt"))
				.andExpect(jsonPath("$.claimId").value(10))
				.andExpect(jsonPath("$.approvedAmount").value(4000))
				.andExpect(jsonPath("$.paymentStatus").value("PENDING"))
				.andRespond(withStatus(HttpStatus.CREATED)
						.contentType(MediaType.APPLICATION_JSON)
						.body("{\"settlementId\":3,\"claimId\":10,\"approvedAmount\":4000,\"paymentStatus\":\"PENDING\"}"));

		Map<String, Object> settlement = settlementClient.createSettlement(10L, new BigDecimal("4000"), "Bearer admin-jwt");

		server.verify();
		assertThat(((Number) settlement.get("settlementId")).longValue()).isEqualTo(3L);
		assertThat(settlement.get("paymentStatus")).isEqualTo("PENDING");
	}

	@Test
	@DisplayName("SettlementClient preserves 409 Conflict when settlement already exists")
	void settlementClientPreserves409Conflict() {
		server.expect(requestTo("http://SETTLEMENT-SERVICE/settlements"))
				.andExpect(method(HttpMethod.POST))
				.andRespond(withStatus(HttpStatus.CONFLICT)
						.contentType(MediaType.APPLICATION_JSON)
						.body("{\"status\":\"error\",\"message\":\"Settlement already exists for claim 10\"}"));

		Map<String, Object> error = settlementClient.createSettlement(10L, new BigDecimal("4000"), "Bearer admin-jwt");

		server.verify();
		assertThat(error.get("status")).isEqualTo("error");
		assertThat(error.get("httpStatus")).isEqualTo(409);
	}
}

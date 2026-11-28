package vanguard.claim.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

/**
 * Claim -> Policy inter-service call. Uses the load-balanced logical name
 * "POLICY-SERVICE" (resolved through Eureka) rather than a hardcoded host,
 * and forwards the caller's bearer token so Policy Service's own JWT
 * filter and ownership checks enforce access.
 */
@Component
public class PolicyClient {

	private static final String POLICIES_BASE_URL = "http://POLICY-SERVICE/policies";
	private static final String POLICY_BY_ID_URL = POLICIES_BASE_URL + "/{id}";

	private final RestTemplate restTemplate;

	public PolicyClient(RestTemplate restTemplate) {
		this.restTemplate = restTemplate;
	}

	@SuppressWarnings("unchecked")
	public Map<String, Object> getPolicy(Long policyId, String bearerToken) {
		HttpHeaders headers = new HttpHeaders();
		headers.set(HttpHeaders.AUTHORIZATION, bearerToken);
		HttpEntity<Void> request = new HttpEntity<>(headers);

		try {
			var response = restTemplate.exchange(
					POLICY_BY_ID_URL,
					HttpMethod.GET,
					request,
					Map.class,
					policyId
			);
			return (Map<String, Object>) response.getBody();
		} catch (HttpStatusCodeException e) {
			int code = e.getStatusCode().value();
			String message;
			if (code == 404) {
				message = "Policy " + policyId + " not found";
			} else if (code == 403) {
				message = "Access denied to policy " + policyId;
			} else {
				message = "Policy Service returned HTTP " + code;
			}
			return errorMap(code, message);
		} catch (Exception e) {
			return errorMap(503, "Policy Service unreachable: " + e.getMessage());
		}
	}

	@SuppressWarnings("unchecked")
	public List<Map<String, Object>> getPolicies(String bearerToken) {
		HttpHeaders headers = new HttpHeaders();
		headers.set(HttpHeaders.AUTHORIZATION, bearerToken);
		HttpEntity<Void> request = new HttpEntity<>(headers);

		try {
			var response = restTemplate.exchange(
					POLICIES_BASE_URL,
					HttpMethod.GET,
					request,
					List.class
			);
			return (List<Map<String, Object>>) response.getBody();
		} catch (Exception e) {
			return null;
		}
	}

	private Map<String, Object> errorMap(int httpStatus, String message) {
		Map<String, Object> map = new HashMap<>();
		map.put("status", "error");
		map.put("httpStatus", httpStatus);
		map.put("message", message);
		return map;
	}
}

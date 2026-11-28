package vanguard.policy.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vanguard.policy.model.Policy;
import vanguard.policy.service.PolicyService;

@RestController
@RequestMapping("/policies")
public class PolicyController {

	private final PolicyService policyService;

	public PolicyController(PolicyService policyService) {
		this.policyService = policyService;
	}

	@PostMapping
	public ResponseEntity<Object> createPolicy(@RequestBody Policy policy) {
		Object result = policyService.addPolicy(policy);
		if (result instanceof Policy) {
			return ResponseEntity.status(HttpStatus.CREATED).body(result);
		}
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(result);
	}

	@GetMapping
	public ResponseEntity<Object> getAllPolicies(Authentication auth) {
		if (isPrivileged(auth)) {
			return ResponseEntity.ok(policyService.getAllPolicies());
		}
		Long userId = extractUserId(auth);
		if (userId == null) {
			return ResponseEntity.status(HttpStatus.FORBIDDEN)
					.body(Map.of("status", "error", "message", "Token is missing userId claim"));
		}
		return ResponseEntity.ok(policyService.getPoliciesByUserId(userId));
	}

	// Called directly by adjusters/policyholders AND by Claim Service
	// (Claim -> Policy) to check coverage before validating a claim.
	@GetMapping("/{id}")
	public ResponseEntity<Object> getPolicyById(@PathVariable Long id, Authentication auth) {
		Object result = policyService.getPolicyById(id);
		if (result instanceof Policy policy) {
			if (!isPrivileged(auth)) {
				Long userId = extractUserId(auth);
				if (userId == null || !userId.equals(policy.getUserId())) {
					return ResponseEntity.status(HttpStatus.FORBIDDEN)
							.body(Map.of("status", "error", "message", "Access denied to policy " + id));
				}
			}
			return ResponseEntity.ok(policy);
		}
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(result);
	}

	@PutMapping("/{id}")
	@SuppressWarnings("unchecked")
	public ResponseEntity<Object> updatePolicy(@PathVariable Long id, @RequestBody Policy policy) {
		Object result = policyService.updatePolicy(id, policy);
		if (result instanceof Policy) {
			return ResponseEntity.ok(result);
		}
		Map<String, Object> map = (Map<String, Object>) result;
		String message = String.valueOf(map.get("message"));
		HttpStatus status = message.contains("not found") ? HttpStatus.NOT_FOUND : HttpStatus.BAD_REQUEST;
		return ResponseEntity.status(status).body(result);
	}

	@DeleteMapping("/{id}")
	@SuppressWarnings("unchecked")
	public ResponseEntity<Object> deletePolicy(@PathVariable Long id) {
		Object result = policyService.deletePolicy(id);
		var map = (Map<String, Object>) result;
		if ("error".equals(map.get("status"))) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND).body(result);
		}
		return ResponseEntity.ok(result);
	}

	private boolean isPrivileged(Authentication auth) {
		if (auth == null) {
			return false;
		}
		return auth.getAuthorities().stream()
				.anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_ADJUSTER".equals(a.getAuthority()));
	}

	private Long extractUserId(Authentication auth) {
		if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
			Object claim = jwt.getClaim("userId");
			if (claim instanceof Number number) {
				return number.longValue();
			}
		}
		return null;
	}
}

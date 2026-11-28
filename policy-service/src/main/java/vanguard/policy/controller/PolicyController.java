package vanguard.policy.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
		return ResponseEntity.status(HttpStatus.CREATED).body(result);
	}

	@GetMapping
	public ResponseEntity<Object> getAllPolicies() {
		return ResponseEntity.ok(policyService.getAllPolicies());
	}

	// Called directly by adjusters/policyholders AND by Claim Service
	// (Claim -> Policy) to check coverage before validating a claim.
	@GetMapping("/{id}")
	public ResponseEntity<Object> getPolicyById(@PathVariable Long id) {
		Object result = policyService.getPolicyById(id);
		if (result instanceof Policy) {
			return ResponseEntity.ok(result);
		}
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(result);
	}

	@PutMapping("/{id}")
	public ResponseEntity<Object> updatePolicy(@PathVariable Long id, @RequestBody Policy policy) {
		Object result = policyService.updatePolicy(id, policy);
		if (result instanceof Policy) {
			return ResponseEntity.ok(result);
		}
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(result);
	}

	@DeleteMapping("/{id}")
	@SuppressWarnings("unchecked")
	public ResponseEntity<Object> deletePolicy(@PathVariable Long id) {
		Object result = policyService.deletePolicy(id);
		var map = (java.util.Map<String, Object>) result;
		if ("error".equals(map.get("status"))) {
			return ResponseEntity.status(HttpStatus.NOT_FOUND).body(result);
		}
		return ResponseEntity.ok(result);
	}
}

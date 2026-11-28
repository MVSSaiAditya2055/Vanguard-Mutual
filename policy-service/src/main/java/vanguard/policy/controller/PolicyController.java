package vanguard.policy.controller;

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
	public Object createPolicy(@RequestBody Policy policy) {
		return policyService.addPolicy(policy);
	}

	@GetMapping
	public Object getAllPolicies() {
		return policyService.getAllPolicies();
	}

	// Called directly by adjusters/policyholders AND by Claim Service
	// (Claim -> Policy) to check coverage before validating a claim.
	@GetMapping("/{id}")
	public Object getPolicyById(@PathVariable Long id) {
		return policyService.getPolicyById(id);
	}

	@PutMapping("/{id}")
	public Object updatePolicy(@PathVariable Long id, @RequestBody Policy policy) {
		return policyService.updatePolicy(id, policy);
	}

	@DeleteMapping("/{id}")
	public Object deletePolicy(@PathVariable Long id) {
		return policyService.deletePolicy(id);
	}
}

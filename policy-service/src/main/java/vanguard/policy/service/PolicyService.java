package vanguard.policy.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vanguard.policy.model.Policy;
import vanguard.policy.repository.PolicyRepository;

@Service
public class PolicyService {

	private final PolicyRepository policyRepository;

	public PolicyService(PolicyRepository policyRepository) {
		this.policyRepository = policyRepository;
	}

	public Policy addPolicy(Policy policy) {
		if (policy.getPolicyStatus() == null) {
			policy.setPolicyStatus("ACTIVE");
		}
		return policyRepository.save(policy);
	}

	public List<Policy> getAllPolicies() {
		return policyRepository.findAll();
	}

	public Object getPolicyById(Long id) {
		return policyRepository.findById(id)
				.<Object>map(p -> p)
				.orElseGet(() -> notFound(id));
	}

	@Transactional
	public Object updatePolicy(Long id, Policy updated) {
		return policyRepository.findById(id).<Object>map(existing -> {
			existing.setUserId(updated.getUserId());
			existing.setCoverageAmount(updated.getCoverageAmount());
			existing.setPolicyStatus(updated.getPolicyStatus());
			return policyRepository.save(existing);
		}).orElseGet(() -> notFound(id));
	}

	@Transactional
	public Object deletePolicy(Long id) {
		Map<String, Object> response = new HashMap<>();
		if (!policyRepository.existsById(id)) {
			return notFound(id);
		}
		policyRepository.deleteById(id);
		response.put("status", "success");
		response.put("message", "Policy " + id + " deleted");
		return response;
	}

	private Map<String, Object> notFound(Long id) {
		Map<String, Object> response = new HashMap<>();
		response.put("status", "error");
		response.put("message", "Policy " + id + " not found");
		return response;
	}
}

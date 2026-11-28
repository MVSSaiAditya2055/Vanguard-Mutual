package vanguard.policy.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vanguard.policy.model.Policy;
import vanguard.policy.repository.PolicyRepository;

@Service
public class PolicyService {

	private static final Set<String> VALID_STATUSES = Set.of("ACTIVE", "EXPIRED", "CANCELLED");

	private final PolicyRepository policyRepository;

	public PolicyService(PolicyRepository policyRepository) {
		this.policyRepository = policyRepository;
	}

	@Transactional
	public Object addPolicy(Policy policy) {
		if (policy.getUserId() == null) {
			return error("userId is required");
		}
		if (policy.getCoverageAmount() == null || policy.getCoverageAmount().compareTo(BigDecimal.ZERO) <= 0) {
			return error("coverageAmount must be greater than 0");
		}
		String status = (policy.getPolicyStatus() == null || policy.getPolicyStatus().isBlank())
				? "ACTIVE"
				: policy.getPolicyStatus().trim().toUpperCase();
		if (!VALID_STATUSES.contains(status)) {
			return error("Invalid policyStatus. Allowed values: ACTIVE, EXPIRED, CANCELLED");
		}
		policy.setPolicyStatus(status);
		return policyRepository.save(policy);
	}

	public List<Policy> getAllPolicies() {
		return policyRepository.findAll();
	}

	public List<Policy> getPoliciesByUserId(Long userId) {
		return policyRepository.findByUserId(userId);
	}

	public Object getPolicyById(Long id) {
		return policyRepository.findById(id)
				.<Object>map(p -> p)
				.orElseGet(() -> notFound(id));
	}

	@Transactional
	public Object updatePolicy(Long id, Policy updated) {
		return policyRepository.findById(id).<Object>map(existing -> {
			if (updated.getUserId() != null) {
				existing.setUserId(updated.getUserId());
			}
			if (updated.getCoverageAmount() != null) {
				if (updated.getCoverageAmount().compareTo(BigDecimal.ZERO) <= 0) {
					return error("coverageAmount must be greater than 0");
				}
				existing.setCoverageAmount(updated.getCoverageAmount());
			}
			if (updated.getPolicyStatus() != null && !updated.getPolicyStatus().isBlank()) {
				String status = updated.getPolicyStatus().trim().toUpperCase();
				if (!VALID_STATUSES.contains(status)) {
					return error("Invalid policyStatus. Allowed values: ACTIVE, EXPIRED, CANCELLED");
				}
				existing.setPolicyStatus(status);
			}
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
		return error("Policy " + id + " not found");
	}

	private Map<String, Object> error(String message) {
		Map<String, Object> response = new HashMap<>();
		response.put("status", "error");
		response.put("message", message);
		return response;
	}
}

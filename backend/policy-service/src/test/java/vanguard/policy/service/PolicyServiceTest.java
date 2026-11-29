package vanguard.policy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import vanguard.policy.model.Policy;
import vanguard.policy.repository.PolicyRepository;

@ExtendWith(MockitoExtension.class)
class PolicyServiceTest {

	@Mock
	private PolicyRepository policyRepository;

	@InjectMocks
	private PolicyService policyService;

	@Test
	@DisplayName("Creates policy with default ACTIVE status when policyStatus is omitted")
	void addsPolicyWithDefaultStatus() {
		Policy input = new Policy();
		input.setUserId(2L);
		input.setCoverageAmount(new BigDecimal("10000"));

		when(policyRepository.save(any(Policy.class))).thenAnswer(inv -> {
			Policy p = inv.getArgument(0);
			p.setPolicyId(1L);
			return p;
		});

		Object result = policyService.addPolicy(input);

		assertThat(result).isInstanceOf(Policy.class);
		Policy saved = (Policy) result;
		assertThat(saved.getPolicyId()).isEqualTo(1L);
		assertThat(saved.getPolicyStatus()).isEqualTo("ACTIVE");
	}

	@Test
	@DisplayName("Rejects policy creation with non-positive coverageAmount or invalid status")
	@SuppressWarnings("unchecked")
	void rejectsInvalidPolicyInputs() {
		Policy zeroCoverage = new Policy();
		zeroCoverage.setUserId(2L);
		zeroCoverage.setCoverageAmount(BigDecimal.ZERO);

		Map<String, Object> res1 = (Map<String, Object>) policyService.addPolicy(zeroCoverage);
		assertThat(res1.get("status")).isEqualTo("error");

		Policy badStatus = new Policy();
		badStatus.setUserId(2L);
		badStatus.setCoverageAmount(new BigDecimal("5000"));
		badStatus.setPolicyStatus("UNKNOWN");

		Map<String, Object> res2 = (Map<String, Object>) policyService.addPolicy(badStatus);
		assertThat(res2.get("status")).isEqualTo("error");
		verify(policyRepository, never()).save(any());
	}

	@Test
	@DisplayName("Supports partial updates without overwriting omitted fields")
	void updatesPolicyPartially() {
		Policy existing = new Policy();
		existing.setPolicyId(1L);
		existing.setUserId(2L);
		existing.setCoverageAmount(new BigDecimal("10000"));
		existing.setPolicyStatus("ACTIVE");

		Policy patch = new Policy();
		patch.setPolicyStatus("EXPIRED");

		when(policyRepository.findById(1L)).thenReturn(Optional.of(existing));
		when(policyRepository.save(any(Policy.class))).thenAnswer(inv -> inv.getArgument(0));

		Object result = policyService.updatePolicy(1L, patch);

		assertThat(result).isInstanceOf(Policy.class);
		Policy updated = (Policy) result;
		assertThat(updated.getUserId()).isEqualTo(2L);
		assertThat(updated.getCoverageAmount()).isEqualByComparingTo("10000");
		assertThat(updated.getPolicyStatus()).isEqualTo("EXPIRED");
	}

	@Test
	@DisplayName("Returns policies scoped by userId")
	void getsPoliciesByUserId() {
		Policy p = new Policy();
		p.setPolicyId(3L);
		p.setUserId(2L);
		when(policyRepository.findByUserId(2L)).thenReturn(List.of(p));

		List<Policy> result = policyService.getPoliciesByUserId(2L);

		assertThat(result).hasSize(1);
		assertThat(result.get(0).getPolicyId()).isEqualTo(3L);
	}

	@Test
	@DisplayName("Returns error map when deleting a non-existent policy")
	@SuppressWarnings("unchecked")
	void deleteNonExistentPolicyReturnsError() {
		when(policyRepository.existsById(99L)).thenReturn(false);

		Map<String, Object> result = (Map<String, Object>) policyService.deletePolicy(99L);

		assertThat(result.get("status")).isEqualTo("error");
		assertThat(result.get("message")).isEqualTo("Policy 99 not found");
	}
}

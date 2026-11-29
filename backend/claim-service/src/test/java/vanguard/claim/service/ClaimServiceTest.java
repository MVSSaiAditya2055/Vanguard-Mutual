package vanguard.claim.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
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

import vanguard.claim.client.PolicyClient;
import vanguard.claim.client.SettlementClient;
import vanguard.claim.model.Claim;
import vanguard.claim.repository.ClaimRepository;

@ExtendWith(MockitoExtension.class)
class ClaimServiceTest {

	@Mock
	private ClaimRepository claimRepository;

	@Mock
	private PolicyClient policyClient;

	@Mock
	private SettlementClient settlementClient;

	@InjectMocks
	private ClaimService claimService;

	@Test
	@DisplayName("Validates claim when policy is ACTIVE and within remaining coverage")
	@SuppressWarnings("unchecked")
	void submitsAndValidatesClaimWithinCoverage() {
		Claim input = claim(null, 1L, "4000", null);
		when(policyClient.getPolicy(1L, "Bearer jwt"))
				.thenReturn(Map.of("policyId", 1, "policyStatus", "ACTIVE", "coverageAmount", 10000));
		when(claimRepository.findByPolicyIdAndStatusIn(eq(1L), anyCollection())).thenReturn(List.of());
		when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));

		Map<String, Object> result = (Map<String, Object>) claimService.submitClaim(input, "Bearer jwt");

		assertThat(result.get("status")).isEqualTo("success");
		assertThat(input.getStatus()).isEqualTo("VALIDATED");
	}

	@Test
	@DisplayName("Rejects claim when cumulative prior VALIDATED/APPROVED claims leave insufficient coverage")
	@SuppressWarnings("unchecked")
	void rejectsClaimExceedingRemainingCoverage() {
		Claim existing = claim(1L, 1L, "7000", "APPROVED");
		Claim next = claim(null, 1L, "4000", null);

		when(policyClient.getPolicy(1L, "Bearer jwt"))
				.thenReturn(Map.of("policyId", 1, "policyStatus", "ACTIVE", "coverageAmount", 10000));
		when(claimRepository.findByPolicyIdAndStatusIn(eq(1L), anyCollection())).thenReturn(List.of(existing));
		when(claimRepository.save(any(Claim.class))).thenAnswer(inv -> inv.getArgument(0));

		Map<String, Object> result = (Map<String, Object>) claimService.submitClaim(next, "Bearer jwt");

		assertThat(result.get("status")).isEqualTo("error");
		assertThat(next.getStatus()).isEqualTo("REJECTED");
		assertThat(String.valueOf(result.get("message"))).contains("remaining coverage limit (3000)");
	}

	@Test
	@DisplayName("Does not persist a claim when claimAmount <= 0 or Policy Service returns 404/403")
	@SuppressWarnings("unchecked")
	void doesNotPersistOnInvalidInputOrPolicyLookupError() {
		Claim zeroClaim = claim(null, 1L, "0", null);
		Map<String, Object> badAmount = (Map<String, Object>) claimService.submitClaim(zeroClaim, "Bearer jwt");
		assertThat(badAmount.get("httpStatus")).isEqualTo(400);

		Claim missingPolicyClaim = claim(null, 99L, "500", null);
		when(policyClient.getPolicy(99L, "Bearer jwt"))
				.thenReturn(Map.of("status", "error", "httpStatus", 404, "message", "Policy 99 not found"));

		Map<String, Object> notFound = (Map<String, Object>) claimService.submitClaim(missingPolicyClaim, "Bearer jwt");
		assertThat(notFound.get("httpStatus")).isEqualTo(404);
		verify(claimRepository, never()).save(any());
	}

	@Test
	@DisplayName("Approves VALIDATED claim and triggers SettlementClient")
	@SuppressWarnings("unchecked")
	void approvesValidatedClaim() {
		Claim validated = claim(1L, 1L, "4000", "VALIDATED");
		when(claimRepository.findById(1L)).thenReturn(Optional.of(validated));
		when(claimRepository.saveAndFlush(validated)).thenReturn(validated);
		when(settlementClient.createSettlement(1L, new BigDecimal("4000"), "Bearer admin"))
				.thenReturn(Map.of("settlementId", 10, "claimId", 1, "paymentStatus", "PENDING"));

		Map<String, Object> result = (Map<String, Object>) claimService.approveClaim(1L, "Bearer admin");

		assertThat(result.get("status")).isEqualTo("success");
		assertThat(validated.getStatus()).isEqualTo("APPROVED");
		assertThat(result.get("settlement")).isNotNull();
	}

	@Test
	@DisplayName("Blocks rejecting an already APPROVED claim")
	@SuppressWarnings("unchecked")
	void blocksRejectingApprovedClaim() {
		Claim approved = claim(1L, 1L, "4000", "APPROVED");
		when(claimRepository.findById(1L)).thenReturn(Optional.of(approved));

		Map<String, Object> result = (Map<String, Object>) claimService.rejectClaim(1L);

		assertThat(result.get("status")).isEqualTo("error");
		assertThat(String.valueOf(result.get("message"))).contains("Only VALIDATED claims can be rejected");
		assertThat(approved.getStatus()).isEqualTo("APPROVED");
		verify(claimRepository, never()).save(any());
	}

	@Test
	@DisplayName("Rejects a VALIDATED claim cleanly")
	@SuppressWarnings("unchecked")
	void rejectsValidatedClaim() {
		Claim validated = claim(2L, 1L, "2000", "VALIDATED");
		when(claimRepository.findById(2L)).thenReturn(Optional.of(validated));

		Map<String, Object> result = (Map<String, Object>) claimService.rejectClaim(2L);

		assertThat(result.get("status")).isEqualTo("success");
		assertThat(validated.getStatus()).isEqualTo("REJECTED");
		verify(claimRepository).save(validated);
	}

	private Claim claim(Long id, Long policyId, String amount, String status) {
		Claim c = new Claim();
		c.setClaimId(id);
		c.setPolicyId(policyId);
		c.setClaimAmount(new BigDecimal(amount));
		c.setStatus(status);
		return c;
	}
}

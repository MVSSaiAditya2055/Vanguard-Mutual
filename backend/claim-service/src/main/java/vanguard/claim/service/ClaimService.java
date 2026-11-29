package vanguard.claim.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import vanguard.claim.client.PolicyClient;
import vanguard.claim.client.SettlementClient;
import vanguard.claim.model.Claim;
import vanguard.claim.repository.ClaimRepository;

@Service
public class ClaimService {

	private static final List<String> COVERAGE_CONSUMING_STATUSES = List.of("VALIDATED", "APPROVED");

	private final ClaimRepository claimRepository;
	private final PolicyClient policyClient;
	private final SettlementClient settlementClient;

	public ClaimService(ClaimRepository claimRepository, PolicyClient policyClient, SettlementClient settlementClient) {
		this.claimRepository = claimRepository;
		this.policyClient = policyClient;
		this.settlementClient = settlementClient;
	}

	/**
	 * Submits a claim and immediately runs it through Policy Service
	 * (Claim -> Policy) to check ownership, verify the policy is ACTIVE,
	 * and verify the claim fits within remaining coverage.
	 */
	@Transactional
	public Object submitClaim(Claim claim, String bearerToken) {
		if (claim.getPolicyId() == null) {
			return error(400, "policyId is required");
		}
		if (claim.getClaimAmount() == null || claim.getClaimAmount().compareTo(BigDecimal.ZERO) <= 0) {
			return error(400, "claimAmount must be greater than 0");
		}

		Map<String, Object> policy = policyClient.getPolicy(claim.getPolicyId(), bearerToken);

		if (policy == null) {
			return error(503, "Policy Service returned an empty response");
		}
		if ("error".equals(policy.get("status"))) {
			int httpStatus = policy.get("httpStatus") instanceof Number n ? n.intValue() : 503;
			return error(httpStatus, String.valueOf(policy.get("message")));
		}

		String policyStatus = String.valueOf(policy.get("policyStatus"));
		BigDecimal coverageAmount = new BigDecimal(String.valueOf(policy.get("coverageAmount")));

		BigDecimal usedCoverage = claimRepository
				.findByPolicyIdAndStatusIn(claim.getPolicyId(), COVERAGE_CONSUMING_STATUSES)
				.stream()
				.map(Claim::getClaimAmount)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal remainingCoverage = coverageAmount.subtract(usedCoverage);

		boolean withinCoverage = claim.getClaimAmount().compareTo(remainingCoverage) <= 0;
		boolean policyActive = "ACTIVE".equalsIgnoreCase(policyStatus);

		if (policyActive && withinCoverage) {
			claim.setStatus("VALIDATED");
			claimRepository.save(claim);
			return response(claim, "success", "Claim validated against policy " + claim.getPolicyId());
		} else {
			claim.setStatus("REJECTED");
			claimRepository.save(claim);
			String reason = !policyActive
					? "Policy is not ACTIVE"
					: "Claim amount exceeds remaining coverage limit (" + remainingCoverage + ")";
			return response(claim, "error", reason);
		}
	}

	public List<Claim> getAllClaims() {
		return claimRepository.findAll();
	}

	public Object getClaimsForCaller(String bearerToken) {
		List<Map<String, Object>> policies = policyClient.getPolicies(bearerToken);
		if (policies == null) {
			return error(503, "Policy Service unreachable");
		}
		List<Long> policyIds = policies.stream()
				.map(p -> p.get("policyId"))
				.filter(Number.class::isInstance)
				.map(id -> ((Number) id).longValue())
				.toList();
		if (policyIds.isEmpty()) {
			return List.of();
		}
		return claimRepository.findByPolicyIdIn(policyIds);
	}

	public Object getClaimById(Long id) {
		return claimRepository.findById(id).<Object>map(c -> c).orElseGet(() -> notFound(id));
	}

	public Object getClaimByIdForCaller(Long id, String bearerToken) {
		var claimOpt = claimRepository.findById(id);
		if (claimOpt.isEmpty()) {
			return notFound(id);
		}
		Claim claim = claimOpt.get();
		Map<String, Object> policy = policyClient.getPolicy(claim.getPolicyId(), bearerToken);
		if (policy == null) {
			return error(503, "Policy Service unreachable");
		}
		if ("error".equals(policy.get("status"))) {
			int httpStatus = policy.get("httpStatus") instanceof Number n ? n.intValue() : 503;
			return error(httpStatus, String.valueOf(policy.get("message")));
		}
		return claim;
	}

	/**
	 * Approves a previously VALIDATED claim and triggers claim -> settlement
	 * creation (Claim -> Settlement) for payout processing. Flushes the claim
	 * update first inside the transaction and rolls back if Settlement Service
	 * fails so no orphaned settlement or inconsistent claim state is left behind.
	 */
	@Transactional
	public Object approveClaim(Long id, String bearerToken) {
		var claimOpt = claimRepository.findById(id);
		if (claimOpt.isEmpty()) {
			return notFound(id);
		}

		Claim claim = claimOpt.get();
		if (!"VALIDATED".equals(claim.getStatus())) {
			return response(claim, "error", "Only VALIDATED claims can be approved (current status: " + claim.getStatus() + ")");
		}

		claim.setStatus("APPROVED");
		claimRepository.saveAndFlush(claim);

		Map<String, Object> settlement = settlementClient.createSettlement(claim.getClaimId(), claim.getClaimAmount(), bearerToken);
		if (settlement == null || "error".equals(settlement.get("status"))) {
			TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
			claim.setStatus("VALIDATED");
			int httpStatus = (settlement != null && settlement.get("httpStatus") instanceof Number n) ? n.intValue() : 503;
			String message = (settlement != null && settlement.get("message") != null)
					? String.valueOf(settlement.get("message"))
					: "Settlement Service returned an empty response";
			Map<String, Object> err = response(claim, "error", "Settlement creation failed: " + message);
			err.put("httpStatus", httpStatus);
			return err;
		}

		Map<String, Object> result = new HashMap<>();
		result.put("status", "success");
		result.put("claim", claim);
		result.put("settlement", settlement);
		return result;
	}

	@Transactional
	public Object rejectClaim(Long id) {
		var claimOpt = claimRepository.findById(id);
		if (claimOpt.isEmpty()) {
			return notFound(id);
		}
		Claim claim = claimOpt.get();
		if (!"VALIDATED".equals(claim.getStatus())) {
			return response(claim, "error", "Only VALIDATED claims can be rejected (current status: " + claim.getStatus() + ")");
		}
		claim.setStatus("REJECTED");
		claimRepository.save(claim);
		return response(claim, "success", "Claim rejected");
	}

	private Map<String, Object> response(Claim claim, String status, String message) {
		Map<String, Object> response = new HashMap<>();
		response.put("status", status);
		response.put("message", message);
		response.put("claim", claim);
		return response;
	}

	private Map<String, Object> notFound(Long id) {
		return error(404, "Claim " + id + " not found");
	}

	private Map<String, Object> error(int httpStatus, String message) {
		Map<String, Object> response = new HashMap<>();
		response.put("status", "error");
		response.put("httpStatus", httpStatus);
		response.put("message", message);
		return response;
	}
}

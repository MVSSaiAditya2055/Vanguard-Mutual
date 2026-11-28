package vanguard.claim.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import vanguard.claim.client.PolicyClient;
import vanguard.claim.client.SettlementClient;
import vanguard.claim.model.Claim;
import vanguard.claim.repository.ClaimRepository;

@Service
public class ClaimService {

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
	 * (Claim -> Policy) to check the policy is ACTIVE and the claim amount
	 * is within the coverage limit.
	 */
	public Object submitClaim(Claim claim, String bearerToken) {
		Map<String, Object> policy = policyClient.getPolicy(claim.getPolicyId(), bearerToken);

		if (policy == null || "error".equals(policy.get("status"))) {
			claim.setStatus("REJECTED");
			claimRepository.save(claim);
			return response(claim, "error", "Policy lookup failed: " + policy);
		}

		String policyStatus = String.valueOf(policy.get("policyStatus"));
		BigDecimal coverageAmount = new BigDecimal(String.valueOf(policy.get("coverageAmount")));

		boolean withinCoverage = claim.getClaimAmount().compareTo(coverageAmount) <= 0;
		boolean policyActive = "ACTIVE".equalsIgnoreCase(policyStatus);

		if (policyActive && withinCoverage) {
			claim.setStatus("VALIDATED");
			claimRepository.save(claim);
			return response(claim, "success", "Claim validated against policy " + claim.getPolicyId());
		} else {
			claim.setStatus("REJECTED");
			claimRepository.save(claim);
			String reason = !policyActive ? "Policy is not ACTIVE" : "Claim amount exceeds coverage limit";
			return response(claim, "error", reason);
		}
	}

	public List<Claim> getAllClaims() {
		return claimRepository.findAll();
	}

	public Object getClaimById(Long id) {
		return claimRepository.findById(id).<Object>map(c -> c).orElseGet(() -> notFound(id));
	}

	/**
	 * Approves a previously VALIDATED claim and triggers claim -> settlement
	 * creation (Claim -> Settlement) for payout processing.
	 */
	public Object approveClaim(Long id, String bearerToken) {
		var claimOpt = claimRepository.findById(id);
		if (claimOpt.isEmpty()) {
			return notFound(id);
		}

		Claim claim = claimOpt.get();
		if (!"VALIDATED".equals(claim.getStatus())) {
			return response(claim, "error", "Only VALIDATED claims can be approved (current status: " + claim.getStatus() + ")");
		}

		Map<String, Object> settlement = settlementClient.createSettlement(claim.getClaimId(), claim.getClaimAmount(), bearerToken);
		if (settlement == null || "error".equals(settlement.get("status"))) {
			return response(claim, "error", "Settlement creation failed: " + settlement);
		}

		claim.setStatus("APPROVED");
		claimRepository.save(claim);

		Map<String, Object> result = new HashMap<>();
		result.put("status", "success");
		result.put("claim", claim);
		result.put("settlement", settlement);
		return result;
	}

	public Object rejectClaim(Long id) {
		var claimOpt = claimRepository.findById(id);
		if (claimOpt.isEmpty()) {
			return notFound(id);
		}
		Claim claim = claimOpt.get();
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
		Map<String, Object> response = new HashMap<>();
		response.put("status", "error");
		response.put("message", "Claim " + id + " not found");
		return response;
	}
}

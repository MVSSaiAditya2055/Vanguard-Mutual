package vanguard.settlement.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vanguard.settlement.model.Settlement;
import vanguard.settlement.repository.SettlementRepository;

@Service
public class SettlementService {

	private static final Set<String> VALID_STATUSES = Set.of("PENDING", "PAID");

	private final SettlementRepository settlementRepository;

	public SettlementService(SettlementRepository settlementRepository) {
		this.settlementRepository = settlementRepository;
	}

	/** Created by Claim Service once an adjuster approves a validated claim. */
	@Transactional
	public Object createSettlement(Settlement settlement) {
		if (settlement.getClaimId() == null) {
			return error("claimId is required");
		}
		if (settlement.getApprovedAmount() == null || settlement.getApprovedAmount().compareTo(BigDecimal.ZERO) <= 0) {
			return error("approvedAmount must be greater than 0");
		}
		if (settlementRepository.existsByClaimId(settlement.getClaimId())) {
			return error("Settlement already exists for claim " + settlement.getClaimId());
		}

		String status = (settlement.getPaymentStatus() == null || settlement.getPaymentStatus().isBlank())
				? "PENDING"
				: settlement.getPaymentStatus().trim().toUpperCase();
		if (!VALID_STATUSES.contains(status)) {
			return error("Invalid paymentStatus. Allowed values: PENDING, PAID");
		}
		settlement.setPaymentStatus(status);
		return settlementRepository.save(settlement);
	}

	public List<Settlement> getAllSettlements() {
		return settlementRepository.findAll();
	}

	public Object getSettlementById(Long id) {
		return settlementRepository.findById(id).<Object>map(s -> s).orElseGet(() -> notFound(id));
	}

	/** Executes the payout, marking the settlement PAID. */
	@Transactional
	public Object pay(Long id) {
		var settlementOpt = settlementRepository.findById(id);
		if (settlementOpt.isEmpty()) {
			return notFound(id);
		}
		Settlement settlement = settlementOpt.get();
		if (!"PENDING".equals(settlement.getPaymentStatus())) {
			return errorResponse(settlement, "Settlement is not PENDING (current status: " + settlement.getPaymentStatus() + ")");
		}
		settlement.setPaymentStatus("PAID");
		settlementRepository.save(settlement);

		Map<String, Object> response = new HashMap<>();
		response.put("status", "success");
		response.put("message", "Payout of " + settlement.getApprovedAmount() + " executed for claim " + settlement.getClaimId());
		response.put("settlement", settlement);
		return response;
	}

	private Map<String, Object> notFound(Long id) {
		return error("Settlement " + id + " not found");
	}

	private Map<String, Object> error(String message) {
		Map<String, Object> response = new HashMap<>();
		response.put("status", "error");
		response.put("message", message);
		return response;
	}

	private Map<String, Object> errorResponse(Settlement settlement, String message) {
		Map<String, Object> response = new HashMap<>();
		response.put("status", "error");
		response.put("message", message);
		response.put("settlement", settlement);
		return response;
	}
}

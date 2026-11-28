package vanguard.settlement.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vanguard.settlement.model.Settlement;
import vanguard.settlement.service.SettlementService;

@RestController
@RequestMapping("/settlements")
public class SettlementController {

	private final SettlementService settlementService;

	public SettlementController(SettlementService settlementService) {
		this.settlementService = settlementService;
	}

	// Called by Claim Service (Claim -> Settlement) after claim approval.
	@PostMapping
	public Object createSettlement(@RequestBody Settlement settlement) {
		return settlementService.createSettlement(settlement);
	}

	@GetMapping
	public Object getAllSettlements() {
		return settlementService.getAllSettlements();
	}

	@GetMapping("/{id}")
	public Object getSettlementById(@PathVariable Long id) {
		return settlementService.getSettlementById(id);
	}

	@PostMapping("/{id}/pay")
	public Object pay(@PathVariable Long id) {
		return settlementService.pay(id);
	}
}

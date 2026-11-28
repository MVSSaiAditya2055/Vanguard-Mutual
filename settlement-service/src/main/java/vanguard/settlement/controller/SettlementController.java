package vanguard.settlement.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
	@SuppressWarnings("unchecked")
	public ResponseEntity<Object> createSettlement(@RequestBody Settlement settlement) {
		Object result = settlementService.createSettlement(settlement);
		if (result instanceof Settlement) {
			return ResponseEntity.status(HttpStatus.CREATED).body(result);
		}
		Map<String, Object> map = (Map<String, Object>) result;
		String message = String.valueOf(map.get("message"));
		HttpStatus status = message.contains("already exists") ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
		return ResponseEntity.status(status).body(result);
	}

	@GetMapping
	public ResponseEntity<Object> getAllSettlements() {
		return ResponseEntity.ok(settlementService.getAllSettlements());
	}

	@GetMapping("/{id}")
	public ResponseEntity<Object> getSettlementById(@PathVariable Long id) {
		Object result = settlementService.getSettlementById(id);
		if (result instanceof Settlement) {
			return ResponseEntity.ok(result);
		}
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(result);
	}

	@PostMapping("/{id}/pay")
	@SuppressWarnings("unchecked")
	public ResponseEntity<Object> pay(@PathVariable Long id) {
		Object result = settlementService.pay(id);
		if (!(result instanceof Map)) {
			return ResponseEntity.ok(result);
		}
		Map<String, Object> map = (Map<String, Object>) result;
		if (!"error".equals(map.get("status"))) {
			return ResponseEntity.ok(result);
		}
		String message = String.valueOf(map.get("message"));
		HttpStatus status = message.contains("not found") ? HttpStatus.NOT_FOUND : HttpStatus.CONFLICT;
		return ResponseEntity.status(status).body(result);
	}
}
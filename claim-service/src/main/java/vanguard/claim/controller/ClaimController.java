package vanguard.claim.controller;

import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vanguard.claim.model.Claim;
import vanguard.claim.service.ClaimService;

@RestController
@RequestMapping("/claims")
public class ClaimController {

	private final ClaimService claimService;

	public ClaimController(ClaimService claimService) {
		this.claimService = claimService;
	}

	// Every branch of submitClaim() persists the Claim (VALIDATED or
	// REJECTED is still a successfully created+processed record), so this
	// is always 201 Created - the body's "status"/claim.status fields carry
	// the business outcome, not the HTTP outcome.
	@PostMapping
	public ResponseEntity<Object> submitClaim(@RequestBody Claim claim, @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
		Object result = claimService.submitClaim(claim, authHeader);
		return ResponseEntity.status(HttpStatus.CREATED).body(result);
	}

	@GetMapping
	public ResponseEntity<Object> getAllClaims() {
		return ResponseEntity.ok(claimService.getAllClaims());
	}

	@GetMapping("/{id}")
	public ResponseEntity<Object> getClaimById(@PathVariable Long id) {
		Object result = claimService.getClaimById(id);
		if (result instanceof Claim) {
			return ResponseEntity.ok(result);
		}
		return ResponseEntity.status(HttpStatus.NOT_FOUND).body(result);
	}

	@PostMapping("/{id}/approve")
	@SuppressWarnings("unchecked")
	public ResponseEntity<Object> approveClaim(@PathVariable Long id, @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
		Object result = claimService.approveClaim(id, authHeader);
		return ResponseEntity.status(statusFor(result)).body(result);
	}

	@PostMapping("/{id}/reject")
	@SuppressWarnings("unchecked")
	public ResponseEntity<Object> rejectClaim(@PathVariable Long id) {
		Object result = claimService.rejectClaim(id);
		return ResponseEntity.status(statusFor(result)).body(result);
	}

	/**
	 * ClaimService returns a Map with "status":"error" for both
	 * "claim not found" and "claim is in the wrong state to do this".
	 * The only way to tell them apart without changing ClaimService is the
	 * message text every not-found case already uses consistently
	 * ("Claim X not found"), so that's what this checks.
	 */
	@SuppressWarnings("unchecked")
	private HttpStatus statusFor(Object result) {
		if (!(result instanceof Map)) {
			return HttpStatus.OK;
		}
		Map<String, Object> map = (Map<String, Object>) result;
		if (!"error".equals(map.get("status"))) {
			return HttpStatus.OK;
		}
		String message = String.valueOf(map.get("message"));
		return message.contains("not found") ? HttpStatus.NOT_FOUND : HttpStatus.CONFLICT;
	}
}
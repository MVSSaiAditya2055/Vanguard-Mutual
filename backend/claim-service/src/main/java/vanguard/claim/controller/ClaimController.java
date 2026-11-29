package vanguard.claim.controller;

import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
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

	// Returns 400/403/404/503 if pre-validation or policy lookup fails (no
	// bogus claim persisted). Returns 201 Created once the claim is persisted
	// with its VALIDATED or REJECTED business outcome.
	@PostMapping
	@SuppressWarnings("unchecked")
	public ResponseEntity<Object> submitClaim(@RequestBody Claim claim, @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
		Object result = claimService.submitClaim(claim, authHeader);
		if (result instanceof Map<?, ?> raw && raw.containsKey("httpStatus")) {
			Map<String, Object> map = (Map<String, Object>) raw;
			int code = ((Number) map.remove("httpStatus")).intValue();
			return ResponseEntity.status(code).body(map);
		}
		return ResponseEntity.status(HttpStatus.CREATED).body(result);
	}

	@GetMapping
	public ResponseEntity<Object> getAllClaims(Authentication auth, @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
		if (isPrivileged(auth)) {
			return ResponseEntity.ok(claimService.getAllClaims());
		}
		Object result = claimService.getClaimsForCaller(authHeader);
		if (result instanceof Map) {
			return ResponseEntity.status(statusFor(result)).body(result);
		}
		return ResponseEntity.ok(result);
	}

	@GetMapping("/{id}")
	public ResponseEntity<Object> getClaimById(@PathVariable Long id, Authentication auth,
			@RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
		Object result = isPrivileged(auth)
				? claimService.getClaimById(id)
				: claimService.getClaimByIdForCaller(id, authHeader);
		if (result instanceof Claim) {
			return ResponseEntity.ok(result);
		}
		return ResponseEntity.status(statusFor(result)).body(result);
	}

	@PostMapping("/{id}/approve")
	public ResponseEntity<Object> approveClaim(@PathVariable Long id, @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
		Object result = claimService.approveClaim(id, authHeader);
		return ResponseEntity.status(statusFor(result)).body(result);
	}

	@PostMapping("/{id}/reject")
	public ResponseEntity<Object> rejectClaim(@PathVariable Long id) {
		Object result = claimService.rejectClaim(id);
		return ResponseEntity.status(statusFor(result)).body(result);
	}

	@SuppressWarnings("unchecked")
	private HttpStatus statusFor(Object result) {
		if (!(result instanceof Map)) {
			return HttpStatus.OK;
		}
		Map<String, Object> map = (Map<String, Object>) result;
		if (map.containsKey("httpStatus")) {
			int code = ((Number) map.remove("httpStatus")).intValue();
			HttpStatus resolved = HttpStatus.resolve(code);
			return resolved != null ? resolved : HttpStatus.INTERNAL_SERVER_ERROR;
		}
		if (!"error".equals(map.get("status"))) {
			return HttpStatus.OK;
		}
		String message = String.valueOf(map.get("message"));
		return message.contains("not found") ? HttpStatus.NOT_FOUND : HttpStatus.CONFLICT;
	}

	private boolean isPrivileged(Authentication auth) {
		if (auth == null) {
			return false;
		}
		return auth.getAuthorities().stream()
				.anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_ADJUSTER".equals(a.getAuthority()));
	}
}
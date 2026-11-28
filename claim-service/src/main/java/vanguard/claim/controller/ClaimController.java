package vanguard.claim.controller;

import org.springframework.http.HttpHeaders;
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

	@PostMapping
	public Object submitClaim(@RequestBody Claim claim, @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
		return claimService.submitClaim(claim, authHeader);
	}

	@GetMapping
	public Object getAllClaims() {
		return claimService.getAllClaims();
	}

	@GetMapping("/{id}")
	public Object getClaimById(@PathVariable Long id) {
		return claimService.getClaimById(id);
	}

	@PostMapping("/{id}/approve")
	public Object approveClaim(@PathVariable Long id, @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
		return claimService.approveClaim(id, authHeader);
	}

	@PostMapping("/{id}/reject")
	public Object rejectClaim(@PathVariable Long id) {
		return claimService.rejectClaim(id);
	}
}

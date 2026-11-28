package vanguard.auth.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vanguard.auth.service.AuthService;

@RestController
@RequestMapping("/auth")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	// { "username": "...", "password": "...", "role": "POLICYHOLDER" | "ADJUSTER" | "ADMIN" }
	@PostMapping("/register")
	@SuppressWarnings("unchecked")
	public ResponseEntity<Map<String, Object>> register(@RequestBody Map<String, Object> data) {
		String username = data.get("username") != null ? data.get("username").toString() : null;
		String password = data.get("password") != null ? data.get("password").toString() : null;
		String role = data.get("role") != null ? data.get("role").toString() : "POLICYHOLDER";

		Map<String, Object> result = (Map<String, Object>) authService.register(username, password, role);

		if ("error".equals(result.get("status"))) {
			String message = String.valueOf(result.get("message"));
			HttpStatus status = message.contains("already exists") ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
			return ResponseEntity.status(status).body(result);
		}
		return ResponseEntity.status(HttpStatus.CREATED).body(result);
	}

	// { "username": "...", "password": "..." } -> { userId, token, role }
	@PostMapping("/login")
	@SuppressWarnings("unchecked")
	public ResponseEntity<Map<String, Object>> login(@RequestBody Map<String, Object> data) {
		String username = data.get("username") != null ? data.get("username").toString() : null;
		String password = data.get("password") != null ? data.get("password").toString() : null;

		Map<String, Object> result = (Map<String, Object>) authService.login(username, password);

		if ("error".equals(result.get("status"))) {
			String message = String.valueOf(result.get("message"));
			HttpStatus status = message.contains("required") ? HttpStatus.BAD_REQUEST : HttpStatus.UNAUTHORIZED;
			return ResponseEntity.status(status).body(result);
		}
		return ResponseEntity.ok(result);
	}
}
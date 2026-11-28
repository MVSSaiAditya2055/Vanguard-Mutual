package vanguard.auth.controller;

import java.util.Map;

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
	public Object register(@RequestBody Map<String, Object> data) {
		String username = data.get("username").toString();
		String password = data.get("password").toString();
		String role = data.getOrDefault("role", "POLICYHOLDER").toString();
		return authService.register(username, password, role);
	}

	// { "username": "...", "password": "..." } -> { token, role }
	@PostMapping("/login")
	public Object login(@RequestBody Map<String, Object> data) {
		String username = data.get("username").toString();
		String password = data.get("password").toString();
		return authService.login(username, password);
	}
}

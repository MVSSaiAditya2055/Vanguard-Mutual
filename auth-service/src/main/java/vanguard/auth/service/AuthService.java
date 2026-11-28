package vanguard.auth.service;

import java.util.HashMap;
import java.util.Map;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vanguard.auth.model.User;
import vanguard.auth.repository.UserRepository;

@Service
public class AuthService {

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtService jwtService;

	public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.jwtService = jwtService;
	}

	/** Registers a new policyholder/adjuster/admin login. */
	@Transactional
	public Object register(String username, String password, String role) {
		Map<String, Object> response = new HashMap<>();
		try {
			if (userRepository.existsByUsername(username)) {
				throw new IllegalStateException("Username already exists");
			}

			User user = new User();
			user.setUsername(username);
			user.setPassword(passwordEncoder.encode(password));
			user.setRole(role.toUpperCase());
			userRepository.save(user);

			response.put("status", "success");
			response.put("message", "User registered successfully");
		} catch (Exception e) {
			response.put("status", "error");
			response.put("message", e.getMessage());
		}
		return response;
	}

	/** Validates credentials and issues a JWT carrying username + role. */
	public Object login(String username, String password) {
		Map<String, Object> response = new HashMap<>();
		try {
			User user = userRepository.findByUsername(username);
			if (user == null || !passwordEncoder.matches(password, user.getPassword())) {
				throw new IllegalStateException("Invalid credentials");
			}

			String token = jwtService.generateToken(user.getUsername(), user.getRole());

			response.put("status", "success");
			response.put("token", token);
			response.put("role", user.getRole());
		} catch (Exception e) {
			response.put("status", "error");
			response.put("message", e.getMessage());
		}
		return response;
	}
}

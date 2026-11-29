package vanguard.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import vanguard.auth.model.User;
import vanguard.auth.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

	@Mock
	private UserRepository userRepository;

	@Mock
	private PasswordEncoder passwordEncoder;

	@Mock
	private JwtService jwtService;

	@InjectMocks
	private AuthService authService;

	@Test
	@DisplayName("Registers user with normalized role and returns userId")
	@SuppressWarnings("unchecked")
	void registersUserSuccessfully() {
		when(userRepository.existsByUsername("holder1")).thenReturn(false);
		when(passwordEncoder.encode("pass123")).thenReturn("$2a$encoded");
		when(userRepository.save(any(User.class))).thenAnswer(inv -> {
			User u = inv.getArgument(0);
			u.setId(2L);
			return u;
		});

		Map<String, Object> result = (Map<String, Object>) authService.register(" holder1 ", "pass123", "policyholder");

		assertThat(result.get("status")).isEqualTo("success");
		assertThat(result.get("userId")).isEqualTo(2L);
		assertThat(result.get("role")).isEqualTo("POLICYHOLDER");
	}

	@Test
	@DisplayName("Rejects duplicate username on register")
	@SuppressWarnings("unchecked")
	void rejectsDuplicateUsername() {
		when(userRepository.existsByUsername("admin1")).thenReturn(true);

		Map<String, Object> result = (Map<String, Object>) authService.register("admin1", "pass123", "ADMIN");

		assertThat(result.get("status")).isEqualTo("error");
		assertThat(result.get("message")).isEqualTo("Username already exists");
		verify(userRepository, never()).save(any());
	}

	@Test
	@DisplayName("Rejects invalid role on register")
	@SuppressWarnings("unchecked")
	void rejectsInvalidRole() {
		Map<String, Object> result = (Map<String, Object>) authService.register("user1", "pass123", "SUPERHERO");

		assertThat(result.get("status")).isEqualTo("error");
		assertThat(String.valueOf(result.get("message"))).contains("Invalid role");
		verify(userRepository, never()).save(any());
	}

	@Test
	@DisplayName("Rejects blank credentials on register")
	@SuppressWarnings("unchecked")
	void rejectsBlankCredentialsOnRegister() {
		Map<String, Object> result = (Map<String, Object>) authService.register(" ", "", "ADMIN");

		assertThat(result.get("status")).isEqualTo("error");
		assertThat(String.valueOf(result.get("message"))).contains("required");
	}

	@Test
	@DisplayName("Logs in with valid credentials and returns userId, token, and role")
	@SuppressWarnings("unchecked")
	void logsInSuccessfully() {
		User user = new User();
		user.setId(5L);
		user.setUsername("admin1");
		user.setPassword("$2a$encoded");
		user.setRole("ADMIN");

		when(userRepository.findByUsername("admin1")).thenReturn(user);
		when(passwordEncoder.matches("pass123", "$2a$encoded")).thenReturn(true);
		when(jwtService.generateToken(5L, "admin1", "ADMIN")).thenReturn("jwt-token");

		Map<String, Object> result = (Map<String, Object>) authService.login("admin1", "pass123");

		assertThat(result.get("status")).isEqualTo("success");
		assertThat(result.get("userId")).isEqualTo(5L);
		assertThat(result.get("token")).isEqualTo("jwt-token");
		assertThat(result.get("role")).isEqualTo("ADMIN");
	}

	@Test
	@DisplayName("Rejects invalid password on login")
	@SuppressWarnings("unchecked")
	void rejectsInvalidPassword() {
		User user = new User();
		user.setId(5L);
		user.setUsername("admin1");
		user.setPassword("$2a$encoded");
		user.setRole("ADMIN");

		when(userRepository.findByUsername("admin1")).thenReturn(user);
		when(passwordEncoder.matches("wrong", "$2a$encoded")).thenReturn(false);

		Map<String, Object> result = (Map<String, Object>) authService.login("admin1", "wrong");

		assertThat(result.get("status")).isEqualTo("error");
		assertThat(result.get("message")).isEqualTo("Invalid credentials");
	}
}

package vanguard.auth.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import vanguard.auth.service.AuthService;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

	@Mock
	private AuthService authService;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService)).build();
	}

	@Test
	@DisplayName("POST /auth/register returns 201 Created on success")
	void registerReturns201() throws Exception {
		when(authService.register("holder1", "pass123", "POLICYHOLDER"))
				.thenReturn(Map.of("status", "success", "userId", 2L, "role", "POLICYHOLDER"));

		mockMvc.perform(post("/auth/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"holder1\",\"password\":\"pass123\",\"role\":\"POLICYHOLDER\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.userId").value(2))
				.andExpect(jsonPath("$.role").value("POLICYHOLDER"));
	}

	@Test
	@DisplayName("POST /auth/register returns 409 Conflict for duplicate username")
	void registerReturns409OnDuplicate() throws Exception {
		when(authService.register("holder1", "pass123", "POLICYHOLDER"))
				.thenReturn(Map.of("status", "error", "message", "Username already exists"));

		mockMvc.perform(post("/auth/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"holder1\",\"password\":\"pass123\",\"role\":\"POLICYHOLDER\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.message").value("Username already exists"));
	}

	@Test
	@DisplayName("POST /auth/register returns 400 Bad Request when fields are missing")
	void registerReturns400OnMissingFields() throws Exception {
		when(authService.register(null, null, "POLICYHOLDER"))
				.thenReturn(Map.of("status", "error", "message", "Username and password are required"));

		mockMvc.perform(post("/auth/register")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value("error"));
	}

	@Test
	@DisplayName("POST /auth/login returns 200 OK with token on valid credentials")
	void loginReturns200() throws Exception {
		when(authService.login("admin1", "pass123"))
				.thenReturn(Map.of("status", "success", "userId", 1L, "token", "jwt-123", "role", "ADMIN"));

		mockMvc.perform(post("/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"admin1\",\"password\":\"pass123\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.token").value("jwt-123"))
				.andExpect(jsonPath("$.userId").value(1));
	}

	@Test
	@DisplayName("POST /auth/login returns 401 Unauthorized on invalid credentials")
	void loginReturns401OnBadCredentials() throws Exception {
		when(authService.login("admin1", "wrong"))
				.thenReturn(Map.of("status", "error", "message", "Invalid credentials"));

		mockMvc.perform(post("/auth/login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"username\":\"admin1\",\"password\":\"wrong\"}"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value("Invalid credentials"));
	}
}

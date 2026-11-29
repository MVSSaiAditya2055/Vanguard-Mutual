package vanguard.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.sun.net.httpserver.HttpServer;

import vanguard.gateway.controller.GatewayController;
import vanguard.gateway.service.GatewayService;

class GatewayIntegrationTest {

	private HttpServer backendA1;
	private HttpServer backendA2;
	private HttpServer backendB1;
	private DiscoveryClient discoveryClient;
	private MockMvc mockMvc;

	private final AtomicReference<String> lastAuthHeader = new AtomicReference<>();
	private final AtomicReference<String> lastRequestBody = new AtomicReference<>();

	@BeforeEach
	void setUp() throws IOException {
		backendA1 = startServer(200, "{\"instance\":\"A1\"}");
		backendA2 = startServer(200, "{\"instance\":\"A2\"}");
		backendB1 = startServer(201, "{\"instance\":\"B1\",\"created\":true}");

		discoveryClient = mock(DiscoveryClient.class);
		GatewayService gatewayService = new GatewayService(discoveryClient);
		GatewayController gatewayController = new GatewayController(gatewayService);
		mockMvc = MockMvcBuilders.standaloneSetup(gatewayController).build();
	}

	@AfterEach
	void tearDown() {
		if (backendA1 != null) backendA1.stop(0);
		if (backendA2 != null) backendA2.stop(0);
		if (backendB1 != null) backendB1.stop(0);
	}

	@Test
	@DisplayName("Round-robins per service independently without index collision across differing instance counts")
	void roundRobinsPerServiceIndependently() throws Exception {
		when(discoveryClient.getInstances("POLICY-SERVICE")).thenReturn(List.of(
				instance("POLICY-SERVICE", backendA1),
				instance("POLICY-SERVICE", backendA2)
		));
		when(discoveryClient.getInstances("CLAIM-SERVICE")).thenReturn(List.of(
				instance("CLAIM-SERVICE", backendB1)
		));

		mockMvc.perform(get("/POLICY-SERVICE/policies"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.instance").value("A1"));

		mockMvc.perform(get("/POLICY-SERVICE/policies"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.instance").value("A2"));

		// CLAIM-SERVICE has only 1 instance; must NOT throw IndexOutOfBoundsException
		mockMvc.perform(post("/CLAIM-SERVICE/claims")
						.header("Authorization", "Bearer test-jwt")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"policyId\":1,\"claimAmount\":500}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.instance").value("B1"));

		assertThat(lastAuthHeader.get()).isEqualTo("Bearer test-jwt");
		assertThat(lastRequestBody.get()).contains("\"policyId\":1");
	}

	@Test
	@DisplayName("Preserves downstream 4xx/5xx status codes and JSON error bodies instead of returning 500")
	void preservesDownstreamErrorStatusCodes() throws Exception {
		HttpServer errorServer = startServer(404, "{\"status\":\"error\",\"message\":\"Policy 99 not found\"}");
		try {
			when(discoveryClient.getInstances("POLICY-SERVICE")).thenReturn(List.of(
					instance("POLICY-SERVICE", errorServer)
			));

			mockMvc.perform(get("/POLICY-SERVICE/policies/99"))
					.andExpect(status().isNotFound())
					.andExpect(jsonPath("$.status").value("error"))
					.andExpect(jsonPath("$.message").value("Policy 99 not found"));
		} finally {
			errorServer.stop(0);
		}
	}

	@Test
	@DisplayName("Preserves downstream 401 Unauthorized responses cleanly")
	void preservesDownstreamUnauthorized() throws Exception {
		HttpServer unauthorizedServer = startServer(401, "{\"status\":\"error\",\"message\":\"Invalid credentials\"}");
		try {
			when(discoveryClient.getInstances("AUTH-SERVICE")).thenReturn(List.of(
					instance("AUTH-SERVICE", unauthorizedServer)
			));

			mockMvc.perform(post("/AUTH-SERVICE/auth/login")
							.contentType(MediaType.APPLICATION_JSON)
							.content("{\"username\":\"u\",\"password\":\"bad\"}"))
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.message").value("Invalid credentials"));
		} finally {
			unauthorizedServer.stop(0);
		}
	}

	@Test
	@DisplayName("Returns 503 Service Unavailable when no Eureka instances are registered")
	void returns503WhenServiceNotFoundInEureka() throws Exception {
		when(discoveryClient.getInstances("UNKNOWN-SERVICE")).thenReturn(List.of());

		mockMvc.perform(get("/UNKNOWN-SERVICE/anything"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.status").value("error"))
				.andExpect(jsonPath("$.message").value("No instances registered in Eureka for service: UNKNOWN-SERVICE"));
	}

	@Test
	@DisplayName("Returns 502 Bad Gateway when registered downstream instance is unreachable")
	void returns502WhenDownstreamInstanceUnreachable() throws Exception {
		int unusedPort = backendA1.getAddress().getPort();
		backendA1.stop(0);

		ServiceInstance deadInstance = new DefaultServiceInstance(
				"dead-1", "POLICY-SERVICE", "127.0.0.1", unusedPort, false);
		when(discoveryClient.getInstances("POLICY-SERVICE")).thenReturn(List.of(deadInstance));

		mockMvc.perform(get("/POLICY-SERVICE/policies"))
				.andExpect(status().isBadGateway())
				.andExpect(jsonPath("$.status").value("error"));
	}

	private HttpServer startServer(int statusCode, String responseJson) throws IOException {
		HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", exchange -> {
			lastAuthHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
			lastRequestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			byte[] bytes = responseJson.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type", "application/json");
			exchange.sendResponseHeaders(statusCode, bytes.length);
			try (OutputStream os = exchange.getResponseBody()) {
				os.write(bytes);
			}
		});
		server.start();
		return server;
	}

	private ServiceInstance instance(String serviceId, HttpServer server) {
		URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
		return new DefaultServiceInstance(serviceId + "-" + uri.getPort(), serviceId, uri.getHost(), uri.getPort(), false);
	}
}

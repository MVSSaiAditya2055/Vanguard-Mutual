package vanguard.gateway.service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;

@Service
public class GatewayService {

	private final DiscoveryClient DC;
	private final RestClient restClient = RestClient.create();
	private final ConcurrentHashMap<String, AtomicInteger> counters = new ConcurrentHashMap<>();

	public GatewayService(DiscoveryClient DC) {
		this.DC = DC;
	}

	/**
	 * Looks up every instance registered in Eureka under `service`
	 * (e.g. "POLICY-SERVICE") and round-robins across them per service, then
	 * forwards the request as-is - method, downstream path, query string,
	 * Authorization header, Content-Type, and body - preserving downstream
	 * 2xx/4xx/5xx status codes and bodies instead of turning them into 500s.
	 */
	public ResponseEntity<String> invokeInstance(HttpMethod method, String service, String path, String query,
			String authorization, String contentType, String body) {

		List<ServiceInstance> instances = DC.getInstances(service);
		if (instances.isEmpty()) {
			String errorJson = "{\"status\":\"error\",\"message\":\"No instances registered in Eureka for service: "
					+ escapeJson(service) + "\"}";
			return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
					.contentType(MediaType.APPLICATION_JSON)
					.body(errorJson);
		}

		AtomicInteger counter = counters.computeIfAbsent(service.toUpperCase(), k -> new AtomicInteger(0));
		int index = Math.floorMod(counter.getAndIncrement(), instances.size());
		ServiceInstance instance = instances.get(index);

		String url = instance.getUri() + path + (query != null ? "?" + query : "");

		RestClient.RequestBodySpec request = restClient
				.method(method)
				.uri(url)
				.headers(headers -> {
					if (authorization != null) {
						headers.set(HttpHeaders.AUTHORIZATION, authorization);
					}
					if (contentType != null && !contentType.isBlank()) {
						headers.set(HttpHeaders.CONTENT_TYPE, contentType);
					}
				});

		if (body != null && !body.isBlank()) {
			if (contentType == null || contentType.isBlank()) {
				request.contentType(MediaType.APPLICATION_JSON);
			}
			request.body(body);
		}

		try {
			return request.exchange((req, res) -> {
				String responseBody = StreamUtils.copyToString(res.getBody(), StandardCharsets.UTF_8);
				MediaType responseType = res.getHeaders().getContentType();
				ResponseEntity.BodyBuilder builder = ResponseEntity.status(res.getStatusCode());
				if (responseType != null) {
					builder.contentType(responseType);
				}
				return builder.body(responseBody);
			});
		} catch (Exception e) {
			String errorJson = "{\"status\":\"error\",\"message\":\"Downstream service unreachable: "
					+ escapeJson(e.getMessage()) + "\"}";
			return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
					.contentType(MediaType.APPLICATION_JSON)
					.body(errorJson);
		}
	}

	private String escapeJson(String value) {
		if (value == null) {
			return "";
		}
		return value.replace("\\", "\\\\").replace("\"", "\\\"");
	}
}
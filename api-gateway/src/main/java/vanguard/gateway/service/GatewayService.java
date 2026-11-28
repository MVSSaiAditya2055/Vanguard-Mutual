package vanguard.gateway.service;

import java.util.List;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class GatewayService {

	private final DiscoveryClient DC;
	private int current = 0;

	public GatewayService(DiscoveryClient DC) {
		this.DC = DC;
	}

	/**
	 * Looks up every instance registered in Eureka under `service`
	 * (e.g. "POLICY-SERVICE") and round-robins across them, then forwards
	 * the request as-is - method, downstream path, query string, the
	 * caller's Authorization header (so JWT validation still works on the
	 * receiving service), and body - to whichever instance comes up next.
	 */
	public ResponseEntity<String> invokeInstance(HttpMethod method, String service, String path, String query,
			String authorization, String body) {

		List<ServiceInstance> instances = DC.getInstances(service);
		if (instances.isEmpty()) {
			throw new IllegalStateException("No instances registered in Eureka for service: " + service);
		}

		ServiceInstance instance = instances.get(current);
		current = (current + 1) % instances.size();

		String url = instance.getUri() + path + (query != null ? "?" + query : "");

		RestClient.RequestBodySpec request = RestClient.create()
				.method(method)
				.uri(url)
				.headers(headers -> {
					if (authorization != null) {
						headers.set("Authorization", authorization);
					}
				});

		if (body != null && !body.isBlank()) {
			request.contentType(MediaType.APPLICATION_JSON).body(body);
		}

		return request.retrieve().toEntity(String.class);
	}
}
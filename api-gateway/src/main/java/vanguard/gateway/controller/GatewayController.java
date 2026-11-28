package vanguard.gateway.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import vanguard.gateway.service.GatewayService;

@RestController
public class GatewayController {

	GatewayService GS;

	public GatewayController(GatewayService GS) {
		this.GS = GS;
	}

	@RequestMapping("/{service}/**")
	public ResponseEntity<String> route(@PathVariable String service,
			HttpServletRequest request,
			@RequestHeader(value = "Authorization", required = false) String authorization,
			@RequestHeader(value = "Content-Type", required = false) String contentType) throws IOException {

		String downstreamPath = request.getRequestURI().substring(("/" + service).length());
		String query = request.getQueryString();
		HttpMethod method = HttpMethod.valueOf(request.getMethod());

		String body = StreamUtils.copyToString(request.getInputStream(), StandardCharsets.UTF_8);

		return GS.invokeInstance(method, service, downstreamPath, query, authorization, contentType,
				body.isBlank() ? null : body);
	}
}
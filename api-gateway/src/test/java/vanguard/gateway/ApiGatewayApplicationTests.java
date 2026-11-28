package vanguard.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import vanguard.gateway.controller.GatewayController;
import vanguard.gateway.service.GatewayService;

@SpringBootTest(properties = {
		"eureka.client.enabled=false"
})
class ApiGatewayApplicationTests {

	@Autowired
	private GatewayController gatewayController;

	@Autowired
	private GatewayService gatewayService;

	@Test
	@DisplayName("API Gateway context loads and wires controller and service beans")
	void contextLoads() {
		assertThat(gatewayController).isNotNull();
		assertThat(gatewayService).isNotNull();
	}
}

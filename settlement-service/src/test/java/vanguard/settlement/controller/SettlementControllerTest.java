package vanguard.settlement.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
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

import vanguard.settlement.model.Settlement;
import vanguard.settlement.service.SettlementService;

@ExtendWith(MockitoExtension.class)
class SettlementControllerTest {

	@Mock
	private SettlementService settlementService;

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new SettlementController(settlementService)).build();
	}

	@Test
	@DisplayName("POST /settlements returns 201 Created, 400 Bad Request, and 409 Conflict appropriately")
	void createSettlementStatusCodes() throws Exception {
		Settlement saved = settlement(1L, 1L, "4000", "PENDING");
		when(settlementService.createSettlement(any(Settlement.class))).thenReturn(saved);

		mockMvc.perform(post("/settlements")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"claimId\":1,\"approvedAmount\":4000}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.settlementId").value(1));

		when(settlementService.createSettlement(any(Settlement.class)))
				.thenReturn(Map.of("status", "error", "message", "Settlement already exists for claim 1"));

		mockMvc.perform(post("/settlements")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"claimId\":1,\"approvedAmount\":4000}"))
				.andExpect(status().isConflict());

		when(settlementService.createSettlement(any(Settlement.class)))
				.thenReturn(Map.of("status", "error", "message", "approvedAmount must be greater than 0"));

		mockMvc.perform(post("/settlements")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"claimId\":1,\"approvedAmount\":0}"))
				.andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("GET /settlements and GET /settlements/{id} return 200 and 404")
	void getSettlementsEndpoints() throws Exception {
		when(settlementService.getAllSettlements()).thenReturn(List.of(settlement(1L, 1L, "4000", "PENDING")));
		when(settlementService.getSettlementById(99L))
				.thenReturn(Map.of("status", "error", "message", "Settlement 99 not found"));

		mockMvc.perform(get("/settlements"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1));

		mockMvc.perform(get("/settlements/99"))
				.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("POST /settlements/{id}/pay returns 200 on success, 404 if missing, and 409 if already PAID")
	void payEndpointStatusCodes() throws Exception {
		when(settlementService.pay(1L))
				.thenReturn(Map.of("status", "success", "message", "Payout executed"));

		mockMvc.perform(post("/settlements/1/pay"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("success"));

		when(settlementService.pay(2L))
				.thenReturn(Map.of("status", "error", "message", "Settlement is not PENDING (current status: PAID)"));

		mockMvc.perform(post("/settlements/2/pay"))
				.andExpect(status().isConflict());

		when(settlementService.pay(99L))
				.thenReturn(Map.of("status", "error", "message", "Settlement 99 not found"));

		mockMvc.perform(post("/settlements/99/pay"))
				.andExpect(status().isNotFound());
	}

	private Settlement settlement(Long id, Long claimId, String amount, String status) {
		Settlement s = new Settlement();
		s.setSettlementId(id);
		s.setClaimId(claimId);
		s.setApprovedAmount(new BigDecimal(amount));
		s.setPaymentStatus(status);
		return s;
	}
}

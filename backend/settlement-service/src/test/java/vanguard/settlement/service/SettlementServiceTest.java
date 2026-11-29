package vanguard.settlement.service;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import vanguard.settlement.model.Settlement;
import vanguard.settlement.repository.SettlementRepository;

@ExtendWith(MockitoExtension.class)
class SettlementServiceTest {

	@Mock
	private SettlementRepository settlementRepository;

	@InjectMocks
	private SettlementService settlementService;

	@Test
	@DisplayName("Creates settlement with default PENDING paymentStatus")
	void createsSettlementSuccessfully() {
		Settlement input = new Settlement();
		input.setClaimId(1L);
		input.setApprovedAmount(new BigDecimal("4000"));

		when(settlementRepository.existsByClaimId(1L)).thenReturn(false);
		when(settlementRepository.save(any(Settlement.class))).thenAnswer(inv -> {
			Settlement s = inv.getArgument(0);
			s.setSettlementId(10L);
			return s;
		});

		Object result = settlementService.createSettlement(input);

		assertThat(result).isInstanceOf(Settlement.class);
		Settlement saved = (Settlement) result;
		assertThat(saved.getSettlementId()).isEqualTo(10L);
		assertThat(saved.getPaymentStatus()).isEqualTo("PENDING");
	}

	@Test
	@DisplayName("Blocks duplicate settlement for the same claimId and rejects non-positive amounts")
	@SuppressWarnings("unchecked")
	void blocksDuplicateAndInvalidSettlements() {
		Settlement duplicate = new Settlement();
		duplicate.setClaimId(1L);
		duplicate.setApprovedAmount(new BigDecimal("4000"));
		when(settlementRepository.existsByClaimId(1L)).thenReturn(true);

		Map<String, Object> dupRes = (Map<String, Object>) settlementService.createSettlement(duplicate);
		assertThat(dupRes.get("status")).isEqualTo("error");
		assertThat(String.valueOf(dupRes.get("message"))).contains("already exists");

		Settlement negative = new Settlement();
		negative.setClaimId(2L);
		negative.setApprovedAmount(new BigDecimal("-50"));

		Map<String, Object> negRes = (Map<String, Object>) settlementService.createSettlement(negative);
		assertThat(negRes.get("status")).isEqualTo("error");
		verify(settlementRepository, never()).save(any());
	}

	@Test
	@DisplayName("Executes payout on PENDING settlement and blocks double payment")
	@SuppressWarnings("unchecked")
	void executesPayoutAndBlocksDoublePay() {
		Settlement pending = new Settlement();
		pending.setSettlementId(1L);
		pending.setClaimId(1L);
		pending.setApprovedAmount(new BigDecimal("4000"));
		pending.setPaymentStatus("PENDING");

		when(settlementRepository.findById(1L)).thenReturn(Optional.of(pending));

		Map<String, Object> paidRes = (Map<String, Object>) settlementService.pay(1L);
		assertThat(paidRes.get("status")).isEqualTo("success");
		assertThat(pending.getPaymentStatus()).isEqualTo("PAID");

		Map<String, Object> secondAttempt = (Map<String, Object>) settlementService.pay(1L);
		assertThat(secondAttempt.get("status")).isEqualTo("error");
		assertThat(String.valueOf(secondAttempt.get("message"))).contains("not PENDING");
	}
}

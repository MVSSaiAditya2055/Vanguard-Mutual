package vanguard.claim.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import vanguard.claim.model.Claim;

public interface ClaimRepository extends JpaRepository<Claim, Long> {

	List<Claim> findByPolicyIdAndStatusIn(Long policyId, Collection<String> statuses);

	List<Claim> findByPolicyIdIn(Collection<Long> policyIds);
}

package vanguard.policy.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import vanguard.policy.model.Policy;

public interface PolicyRepository extends JpaRepository<Policy, Long> {

	List<Policy> findByUserId(Long userId);
}

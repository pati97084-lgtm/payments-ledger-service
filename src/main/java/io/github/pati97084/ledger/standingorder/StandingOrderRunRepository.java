package io.github.pati97084.ledger.standingorder;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StandingOrderRunRepository extends JpaRepository<StandingOrderRun, Long> {

    Page<StandingOrderRun> findByOrderIdOrderByRunOnDesc(Long orderId, Pageable pageable);
}

package io.github.pati97084.ledger.standingorder;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StandingOrderRepository extends JpaRepository<StandingOrder, Long> {

    Optional<StandingOrder> findByReference(String reference);

    Page<StandingOrder> findBySourceAccountIdOrderByIdDesc(Long accountId, Pageable pageable);

    @Query("""
            select o.id from StandingOrder o
             where o.status = :status and o.nextRunOn <= :today
             order by o.nextRunOn, o.id
            """)
    List<Long> findDueIds(@Param("status") StandingOrderStatus status, @Param("today") LocalDate today);

    /** Locks the order so two schedulers cannot pay the same date twice. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from StandingOrder o where o.id = :id")
    Optional<StandingOrder> findByIdForUpdate(@Param("id") Long id);
}

package io.github.pati97084.ledger.hold;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface HoldRepository extends JpaRepository<Hold, Long> {

    Optional<Hold> findByReference(String reference);

    Page<Hold> findByAccountIdOrderByCreatedAtDesc(Long accountId, Pageable pageable);

    @Query("select sum(h.amount) from Hold h where h.account.id = :accountId and h.status = :status")
    BigDecimal sumAmount(@Param("accountId") Long accountId, @Param("status") HoldStatus status);

    @Query("select h from Hold h where h.status = :status and h.expiresAt <= :now order by h.id")
    List<Hold> findByStatusExpiringBefore(@Param("status") HoldStatus status, @Param("now") Instant now);

    /** Total currently reserved on an account; zero when there are no active holds. */
    default BigDecimal sumActiveAmount(Long accountId) {
        return Objects.requireNonNullElse(sumAmount(accountId, HoldStatus.ACTIVE), BigDecimal.ZERO);
    }

    default List<Hold> findActiveExpiredAt(Instant now) {
        return findByStatusExpiringBefore(HoldStatus.ACTIVE, now);
    }
}

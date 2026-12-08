package io.github.pati97084.ledger.journal;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostingRepository extends JpaRepository<Posting, Long> {

    Page<Posting> findByAccountIdOrderByIdDesc(Long accountId, Pageable pageable);

    @Query("""
            select p from Posting p
            join fetch p.entry
            where p.account.id = :accountId
              and p.createdAt >= :from
              and p.createdAt < :to
            order by p.id
            """)
    List<Posting> findForPeriod(@Param("accountId") Long accountId,
                                @Param("from") Instant from,
                                @Param("to") Instant to);

    /** The last posting before a point in time; its balance is the opening balance of a statement. */
    Optional<Posting> findFirstByAccountIdAndCreatedAtBeforeOrderByIdDesc(Long accountId, Instant before);
}

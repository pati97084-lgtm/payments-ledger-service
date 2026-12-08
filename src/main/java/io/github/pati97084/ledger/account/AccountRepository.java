package io.github.pati97084.ledger.account;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, Long> {

    Optional<Account> findByAccountNumber(String accountNumber);

    boolean existsByAccountNumber(String accountNumber);

    Optional<Account> findFirstByTypeAndCurrencyOrderByIdAsc(AccountType type, String currency);

    Page<Account> findByTypeNot(AccountType type, Pageable pageable);

    Page<Account> findByTypeNotAndOwnerNameContainingIgnoreCase(AccountType type, String ownerName, Pageable pageable);

    /**
     * Locks the given accounts in id order. Always locking in the same order means two
     * transfers between the same pair of accounts in opposite directions cannot deadlock.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id in :ids order by a.id")
    List<Account> findAllByIdForUpdate(@Param("ids") Collection<Long> ids);
}

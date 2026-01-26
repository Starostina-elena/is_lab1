package org.lia.repository.imports;

import org.lia.models.imports.ImportOperation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ImportOperationRepository extends JpaRepository<ImportOperation, Long> {
    Optional<ImportOperation> findByTransactionId(String transactionId);
    
    @Modifying
    @Query("DELETE FROM ImportOperation WHERE transactionId = :transactionId")
    void deleteByTransactionId(@Param("transactionId") String transactionId);
}


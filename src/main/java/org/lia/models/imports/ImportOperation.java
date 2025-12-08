package org.lia.models.imports;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Cache;
import org.hibernate.annotations.CacheConcurrencyStrategy;

import java.time.Instant;

@Entity
@Table(name = "import_operation")
@jakarta.persistence.Cacheable
@Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
public class ImportOperation {

    public enum Status {
        PENDING, IN_PROGRESS, SUCCESS, FAILED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Getter
    private Long id;

    @Getter @Setter
    private String fileName;

    @Getter @Setter
    private Instant createdAt;

    @Getter @Setter
    private Instant finishedAt;

    @Getter @Setter
    @Enumerated(EnumType.STRING)
    private Status status;

    @Getter @Setter
    private Integer processedCount;

    @Getter @Setter
    @Column(columnDefinition = "text")
    private String errorMessage;

    @Getter @Setter
    @Column(name = "storage_object_name")
    private String storageObjectName;

    @Getter @Setter
    @Column(name = "transaction_id")
    private String transactionId;

    public ImportOperation() {}

    public ImportOperation(String fileName, Instant createdAt, Status status) {
        this.fileName = fileName;
        this.createdAt = createdAt;
        this.status = status;
    }
}


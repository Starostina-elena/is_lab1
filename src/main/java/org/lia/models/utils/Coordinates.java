package org.lia.models.utils;

import lombok.Getter;
import lombok.Setter;

import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import org.hibernate.annotations.Cache;
import org.hibernate.annotations.CacheConcurrencyStrategy;

@Entity
@Table(name = "coordinates")
@jakarta.persistence.Cacheable
@Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
public class Coordinates {
    @Getter
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Setter
    @Getter
    @NotNull
    @Column(nullable = false)
    @Min(value = -842, message = "Значение X должно быть больше -842")
    private Integer x;

    @Setter
    @Getter
    @NotNull
    @Column(nullable = false)
    @Max(value = 154, message = "Значение Y должно быть меньше 154")
    private Long y;

}

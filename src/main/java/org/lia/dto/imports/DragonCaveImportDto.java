package org.lia.dto.imports;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class DragonCaveImportDto {
    @NotNull
    private Integer depth;

    public DragonCaveImportDto() {}

}


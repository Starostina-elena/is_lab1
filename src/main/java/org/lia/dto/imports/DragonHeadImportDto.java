package org.lia.dto.imports;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class DragonHeadImportDto {
    @NotNull
    @Min(0)
    private Integer eyesCount;

    public DragonHeadImportDto() {}

}


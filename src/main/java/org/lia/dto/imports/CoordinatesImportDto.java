package org.lia.dto.imports;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class CoordinatesImportDto {
    @NotNull
    @Min(value = -842)
    private Integer x;

    @NotNull
    @Max(value = 154)
    private Long y;

    public CoordinatesImportDto() {}

}


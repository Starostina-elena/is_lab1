package org.lia.dto.imports;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class DragonImportDto {
    @NotNull
    @NotBlank
    private String name;

    @Min(0)
    private Long age;

    private String creationDate;

    @Valid
    @NotNull
    private CoordinatesImportDto coordinates;

    @Valid
    @NotNull
    private DragonCaveImportDto cave;

    @Valid
    private DragonHeadImportDto head;

    private Long killerId;

    private String color;
    private String type;
    private String character;

    public DragonImportDto() {}

}


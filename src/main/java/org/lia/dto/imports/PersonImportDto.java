package org.lia.dto.imports;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Setter
@Getter
public class PersonImportDto {
    @NotNull
    @NotBlank
    private String name;

    private String eyeColor;
    private String hairColor;

    private Long locationId;

    @Valid
    private LocationImportDto location;

    @Min(0)
    private Long weight;

    private String nationality;

    public PersonImportDto() {}

}


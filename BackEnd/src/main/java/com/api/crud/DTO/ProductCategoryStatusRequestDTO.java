package com.api.crud.DTO;

import jakarta.validation.constraints.NotNull;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductCategoryStatusRequestDTO {

    @NotNull
    private Boolean active;
}

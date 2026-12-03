package com.api.crud.DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductCategoryCreateRequestDTO {

    @NotBlank
    @Size(max = 50)
    private String name;
}

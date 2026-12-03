package com.api.crud.DTO;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductCategoryResponseDTO {

    private Long id;
    private String name;
    private boolean active;
}

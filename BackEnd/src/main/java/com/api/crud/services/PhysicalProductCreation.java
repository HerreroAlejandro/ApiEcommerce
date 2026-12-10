package com.api.crud.services;

import com.api.crud.DTO.ProductSaveDTO;
import com.api.crud.exceptions.InvalidRequestException;
import com.api.crud.models.entity.ProductPhysical;
import com.api.crud.models.enums.ProductType;

import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class PhysicalProductCreation implements ProductCreation {
    private final ModelMapper mapper;

    public PhysicalProductCreation(ModelMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public ProductType type() {
        return ProductType.PHYSICAL;
    }

    @Override
    public ProductPhysical create(ProductSaveDTO request) {
        if (StringUtils.hasText(request.getDownloadLink())
                || StringUtils.hasText(request.getLicense())) {
            throw new InvalidRequestException("Physical product cannot have digital product fields");
        }
        return mapper.map(request, ProductPhysical.class);
    }
}

package com.api.crud.services;

import com.api.crud.DTO.ProductSaveDTO;
import com.api.crud.exceptions.InvalidRequestException;
import com.api.crud.models.entity.ProductDigital;
import com.api.crud.models.enums.ProductType;

import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class DigitalProductCreation implements ProductCreation {
    private final ModelMapper mapper;

    public DigitalProductCreation(ModelMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public ProductType type() {
        return ProductType.DIGITAL;
    }

    @Override
    public ProductDigital create(ProductSaveDTO request) {
        if (!StringUtils.hasText(request.getDownloadLink())) {
            throw new InvalidRequestException("Digital product must have a download link");
        }
        if (request.getStockProduct() != null) {
            throw new InvalidRequestException("Digital product cannot have stock");
        }
        return mapper.map(request, ProductDigital.class);
    }
}

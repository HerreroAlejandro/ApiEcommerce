package com.api.crud.services;

import com.api.crud.DTO.ProductCategoryCreateRequestDTO;
import com.api.crud.DTO.ProductCategoryResponseDTO;
import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.exceptions.InvalidRequestException;
import com.api.crud.exceptions.ResourceNotFoundException;
import com.api.crud.models.entity.ProductCategory;
import com.api.crud.repositories.ProductCategoryDao;

import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ProductCategoryService {

    private final ProductCategoryDao categories;
    private final ModelMapper mapper;

    public ProductCategoryService(ProductCategoryDao categories, ModelMapper mapper) {
        this.categories = categories;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<ProductCategoryResponseDTO> getActiveCategories() {
        return categories.getActiveCategories().stream()
                .map(category -> mapper.map(category, ProductCategoryResponseDTO.class))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProductCategoryResponseDTO> getAllCategories() {
        return categories.getAllCategories().stream()
                .map(category -> mapper.map(category, ProductCategoryResponseDTO.class))
                .toList();
    }

    @Transactional
    public ProductCategoryResponseDTO create(ProductCategoryCreateRequestDTO request) {
        if (request == null || request.getName() == null || request.getName().isBlank())
            throw new InvalidRequestException("El nombre de la categoria es obligatorio");

        String name = request.getName().trim();
        if (name.length() > 50)
            throw new InvalidRequestException("La categoria no puede superar 50 caracteres");
        if (categories.getByName(name).isPresent())
            throw new BusinessConflictException("Ya existe una categoria con ese nombre");

        ProductCategory category = new ProductCategory();
        category.setName(name);
        category.setActive(true);
        categories.save(category);
        return mapper.map(category, ProductCategoryResponseDTO.class);
    }

    @Transactional
    public ProductCategoryResponseDTO setActive(Long id, boolean active) {
        ProductCategory category =
                categories
                        .getById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Categoria no encontrada"));
        if (!active && category.isActive() && categories.countProductReferences(category.getName()) > 0)
            throw new BusinessConflictException(
                    "Reasigne los productos asociados antes de desactivar esta categoria");
        category.setActive(active);
        return mapper.map(category, ProductCategoryResponseDTO.class);
    }
}

package com.api.crud.controllers;

import com.api.crud.DTO.ProductCategoryResponseDTO;
import com.api.crud.services.ProductCategoryService;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/categories")
public class ProductCategoryController {

    private final ProductCategoryService categories;

    public ProductCategoryController(ProductCategoryService categories) {
        this.categories = categories;
    }

    @GetMapping
    public ResponseEntity<List<ProductCategoryResponseDTO>> getActiveCategories() {
        return ResponseEntity.ok(categories.getActiveCategories());
    }
}

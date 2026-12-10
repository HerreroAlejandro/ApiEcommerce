package com.api.crud;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.api.crud.DTO.*;
import com.api.crud.config.ModelMapperConfig;
import com.api.crud.models.enums.ProductType;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.ProductCategory;
import com.api.crud.models.entity.ProductDigital;
import com.api.crud.models.entity.ProductPhysical;
import com.api.crud.repositories.ProductLockDao;
import com.api.crud.repositories.ProductCategoryDao;
import com.api.crud.repositories.ProductDao;
import com.api.crud.repositories.ProductCatalogDao;
import com.api.crud.services.AdminProductService;
import com.api.crud.services.DigitalProductCreation;
import com.api.crud.services.InventoryService;
import com.api.crud.services.PhysicalProductCreation;
import com.api.crud.services.ProductCatalogService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.PageRequest;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

class ProductValidationRulesTests {

    private AdminProductService service;

    private ProductCatalogService catalog;

    private ProductDao products;

    private ProductCategoryDao categories;

    private ProductPhysical product;

    @BeforeEach
    void setUp() {
        products = mock(ProductDao.class);
        ModelMapper mapper = mock(ModelMapper.class);
        categories = mock(ProductCategoryDao.class);
        ModelMapper productMapper = new ModelMapperConfig().modelMapper();
        service = new AdminProductService(products, categories, mapper,
                new InventoryService(mock(ProductLockDao.class)),
                List.of(new PhysicalProductCreation(productMapper), new DigitalProductCreation(productMapper)));
        catalog = new ProductCatalogService(mock(ProductCatalogDao.class), mapper);
        product = new ProductPhysical();
        product.setPriceProduct(new BigDecimal("1.99"));
        product.setStockProduct(5);
        when(products.getProductById(1L)).thenReturn(Optional.of(product));
    }

    @Test
    void creationUsesTheSelectedProductTypeAndResolvedCategory() {
        ProductCategory category = new ProductCategory();
        category.setName("Catalogo");
        when(categories.getByName("Catalogo")).thenReturn(Optional.of(category));
        ProductSaveDTO request = new ProductSaveDTO();
        request.setCategory(" Catalogo ");
        request.setType(ProductType.PHYSICAL);
        request.setStockProduct(5);

        service.saveProduct(request);
        verify(products).saveProduct(argThat(saved -> saved instanceof ProductPhysical physical
                && physical.getStockProduct() == 5 && physical.isActive()
                && "Catalogo".equals(physical.getCategory())));

        request.setType(ProductType.DIGITAL);
        assertEquals("Digital product must have a download link",
                assertThrows(InvalidRequestException.class, () -> service.saveProduct(request)).getMessage());

        request.setDownloadLink("https://example.com/file");
        request.setStockProduct(null);
        service.saveProduct(request);
        verify(products).saveProduct(argThat(saved -> saved instanceof ProductDigital digital
                && "https://example.com/file".equals(digital.getDownloadLink()) && digital.isActive()
                && "Catalogo".equals(digital.getCategory())));
    }

    @Test
    void mappedProductsKeepTheTypeOfTheirEntity() {
        ModelMapper mapper = new ModelMapperConfig().modelMapper();
        ProductSaveDTO request = new ProductSaveDTO();
        request.setType(ProductType.DIGITAL);

        assertEquals(ProductType.DIGITAL, mapper.map(request, ProductDigital.class).getType());
        assertEquals(ProductType.PHYSICAL, mapper.map(request, ProductPhysical.class).getType());
    }

    @Test
    void percentageAdjustmentRoundsToTwoDecimalPlaces() {
        assertTrue(
                service.adjustProductPrice(
                        1L, new ProductPriceAdjustmentDTO(new BigDecimal("10"))));
        assertEquals(new BigDecimal("2.19"), product.getPriceProduct());
    }

    @Test
    void unusedActiveOrInactiveProductCanBeDeleted() {
        when(products.deleteProduct(1L)).thenReturn(true);
        product.setActive(true);
        assertTrue(service.deleteProduct(1L));
        product.setActive(false);
        assertTrue(service.deleteProduct(1L));
        verify(products, times(2)).deleteProduct(1L);
    }

    @Test
    void referencedProductCannotBeDeletedOrAutomaticallyDeactivated() {
        product.setActive(true);
        when(products.hasProductReferences(1L)).thenReturn(true);
        BusinessConflictException exception = assertThrows(
                BusinessConflictException.class, () -> service.deleteProduct(1L));
        assertTrue(exception.getMessage().contains("Puede desactivarlo"));
        assertTrue(product.isActive());
        verify(products, never()).deleteProduct(anyLong());
    }

    @Test
    void missingProductPreservesNotFoundBehavior() {
        assertFalse(service.deleteProduct(99L));
        verify(products, never()).hasProductReferences(99L);
        verify(products, never()).deleteProduct(anyLong());
    }

    @Test
    void referenceCreatedDuringDeletionReturnsBusinessConflict() {
        when(products.deleteProduct(1L)).thenThrow(
                new DataIntegrityViolationException("Foreign key"));
        assertThrows(BusinessConflictException.class, () -> service.deleteProduct(1L));
    }

    @Test
    void roundedZeroOrPriceBeyondStorageLimitIsRejectedBeforeMutation() {
        assertThrows(
                InvalidRequestException.class,
                () ->
                        service.adjustProductPrice(
                                1L, new ProductPriceAdjustmentDTO(new BigDecimal("-99.99"))));
        assertEquals(new BigDecimal("1.99"), product.getPriceProduct());
        product.setPriceProduct(new BigDecimal("99999999.99"));
        assertThrows(
                InvalidRequestException.class,
                () ->
                        service.adjustProductPrice(
                                1L, new ProductPriceAdjustmentDTO(BigDecimal.ONE)));
        assertEquals(new BigDecimal("99999999.99"), product.getPriceProduct());
    }

    @Test
    void stockAdjustmentRejectsOverflowAndNegativeResult() {
        ProductStockAdjustmentDTO dto = new ProductStockAdjustmentDTO();
        dto.setAdjustment(1);
        product.setStockProduct(Integer.MAX_VALUE);
        assertThrows(InvalidRequestException.class, () -> service.adjustProductStock(1L, dto));
        assertEquals(Integer.MAX_VALUE, product.getStockProduct());
        product.setStockProduct(1);
        dto.setAdjustment(-2);
        assertThrows(InvalidRequestException.class, () -> service.adjustProductStock(1L, dto));
        assertEquals(1, product.getStockProduct());
    }

    @Test
    void invertedCatalogPricesAndOversizedPagesNeverReachDao() {
        assertThrows(
                InvalidRequestException.class,
                () ->
                        catalog.showProducts(
                                null,
                                null,
                                null,
                                new BigDecimal("100"),
                                new BigDecimal("10"),
                                null,
                                PageRequest.of(0, 10)));
        assertThrows(
                InvalidRequestException.class,
                () ->
                        service.adminShowProducts(
                                null, null, null, null, null, null, null, PageRequest.of(0, 101)));
        verifyNoInteractions(products);
    }

    @Test
    void digitalProductStockChangesAreBusinessConflicts() {
        when(products.getProductById(1L)).thenReturn(Optional.of(new ProductDigital()));
        ProductStockUpdateDTO update = new ProductStockUpdateDTO();
        update.setNewStockProduct(2);
        ProductStockAdjustmentDTO adjustment = new ProductStockAdjustmentDTO();
        adjustment.setAdjustment(1);
        assertThrows(BusinessConflictException.class, () -> service.updateProductStock(1L, update));
        assertThrows(
                BusinessConflictException.class, () -> service.adjustProductStock(1L, adjustment));
    }
}

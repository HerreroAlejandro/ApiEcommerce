package com.api.crud.repositories;

import java.math.BigDecimal;

public record CartSearchCriteria(
        BigDecimal minTotal,
        BigDecimal maxTotal,
        Boolean active,
        Long productId,
        Integer minProductQuantity) {}

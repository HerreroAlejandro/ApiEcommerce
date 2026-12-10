package com.api.crud.repositories;

import com.api.crud.models.entity.Cart;
import com.api.crud.models.entity.Order;
import com.api.crud.models.entity.OrderChangeAudit;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface OrderWorkflowDao {

    void lockUser(Long id);

    long getActivePendingOrderCount(Long userId, LocalDateTime now, LocalDateTime legacyCutoff);

    Optional<Cart> lockCart(Long userId);

    Order lockOrder(Long id);

    void saveAudit(OrderChangeAudit audit);

    void flush();

    List<Long> getExpiredOrderIds(
            LocalDateTime now, LocalDateTime legacyCutoff, long afterId, int limit);
}

CREATE TABLE replacement_shipments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    reference VARCHAR(36) NOT NULL,
    order_item_id BIGINT NOT NULL,
    quantity INT NOT NULL,
    status ENUM('PREPARING', 'SHIPPED', 'DELIVERED', 'CANCELED') NOT NULL,
    carrier VARCHAR(60),
    trackingNumber VARCHAR(80),
    trackingUrl VARCHAR(200),
    shippedAt DATETIME(6),
    deliveredAt DATETIME(6),
    createdAt DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_replacement_reference (reference),
    CONSTRAINT fk_replacement_order_item FOREIGN KEY (order_item_id) REFERENCES order_items (idOrderItem)
);

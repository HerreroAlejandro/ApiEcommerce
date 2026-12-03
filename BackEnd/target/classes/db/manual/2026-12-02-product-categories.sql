-- Run once after backing up the database. Existing product category names are preserved.
CREATE TABLE IF NOT EXISTS product_categories (
    id BIGINT NOT NULL AUTO_INCREMENT,
    name VARCHAR(50) NOT NULL,
    active BIT(1) NOT NULL DEFAULT b'1',
    PRIMARY KEY (id),
    UNIQUE KEY uk_product_categories_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Import existing free-text categories into the managed catalog.
INSERT INTO product_categories (name, active)
SELECT MIN(TRIM(category)), b'1'
FROM products
WHERE category IS NOT NULL AND TRIM(category) <> ''
GROUP BY LOWER(TRIM(category))
ON DUPLICATE KEY UPDATE name = VALUES(name);

-- Preserve products with a missing/blank legacy category under an explicit category.
INSERT INTO product_categories (name, active)
SELECT 'Sin categoría', b'1'
WHERE EXISTS (SELECT 1 FROM products WHERE category IS NULL OR TRIM(category) = '')
  AND NOT EXISTS (SELECT 1 FROM product_categories WHERE LOWER(name) = LOWER('Sin categoría'));

UPDATE products
SET category = 'Sin categoría'
WHERE category IS NULL OR TRIM(category) = '';

-- Normalize case/spacing to the canonical catalog name before enforcing the relation.
UPDATE products p
JOIN product_categories c ON LOWER(TRIM(p.category)) = LOWER(c.name)
SET p.category = c.name;

ALTER TABLE products
    ADD CONSTRAINT fk_products_category_name
    FOREIGN KEY (category) REFERENCES product_categories (name);

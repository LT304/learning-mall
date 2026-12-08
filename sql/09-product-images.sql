-- 已有数据库可以执行此脚本增加商品照片表。
USE learning_mall;

CREATE TABLE IF NOT EXISTS product_image (
    product_id BIGINT NOT NULL PRIMARY KEY,
    content_type VARCHAR(16) NOT NULL,
    image_data MEDIUMBLOB NOT NULL,
    CONSTRAINT fk_product_image_product FOREIGN KEY (product_id) REFERENCES product (id) ON DELETE CASCADE
) ENGINE=InnoDB;

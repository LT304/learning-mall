-- 用于首次初始化 learning-mall 的 MySQL 数据库。
CREATE DATABASE IF NOT EXISTS learning_mall CHARACTER SET utf8mb4;
USE learning_mall;

-- TODO：把 01、02 和 06 的商品表定义合并成一条 CREATE TABLE。
-- 表名 product。id 是 BIGINT 自增主键，name 是 VARCHAR(100) 且不能为空，
-- stock 是 INT 且不能为空，price 是 DECIMAL(10, 2)，可以暂时为空。
-- 使用 CREATE TABLE IF NOT EXISTS 和 ENGINE=InnoDB。
CREATE TABLE IF NOT EXISTS product(
id BIGINT NOT NULL  AUTO_INCREMENT PRIMARY KEY,
name VARCHAR(100) NOT NULL,
stock INT  NOT NULL,
price DECIMAL(10,2)
)ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS product_image (
    product_id BIGINT NOT NULL PRIMARY KEY,
    content_type VARCHAR(16) NOT NULL,
    image_data MEDIUMBLOB NOT NULL,
    CONSTRAINT fk_product_image_product FOREIGN KEY (product_id) REFERENCES product (id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS mall_user (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    account_role VARCHAR(16) NOT NULL DEFAULT 'CUSTOMER',
    UNIQUE (username),
    CONSTRAINT chk_mall_user_role CHECK (account_role IN ('CUSTOMER', 'ADMIN'))
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS cart_item (
    user_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    quantity INT NOT NULL,
    PRIMARY KEY (user_id, product_id),
    CONSTRAINT fk_cart_item_user FOREIGN KEY (user_id) REFERENCES mall_user (id),
    CONSTRAINT fk_cart_item_product FOREIGN KEY (product_id) REFERENCES product (id),
    CONSTRAINT chk_cart_item_quantity CHECK (quantity > 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS mall_order (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    total_amount DECIMAL(19, 2) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    status VARCHAR(16) NOT NULL DEFAULT 'LEGACY',
    CONSTRAINT fk_mall_order_user FOREIGN KEY (user_id) REFERENCES mall_user (id),
    CONSTRAINT chk_mall_order_total CHECK (total_amount >= 0),
    CONSTRAINT chk_mall_order_status CHECK (status IN ('LEGACY', 'PLACED', 'CANCELLED'))
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS mall_order_item (
    order_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    product_name VARCHAR(100) NOT NULL,
    unit_price DECIMAL(19, 2) NOT NULL,
    quantity INT NOT NULL,
    PRIMARY KEY (order_id, product_id),
    CONSTRAINT fk_mall_item_order FOREIGN KEY (order_id) REFERENCES mall_order (id),
    CONSTRAINT fk_mall_item_product FOREIGN KEY (product_id) REFERENCES product (id),
    CONSTRAINT chk_mall_order_item_price CHECK (unit_price >= 0),
    CONSTRAINT chk_mall_order_item_quantity CHECK (quantity > 0)
) ENGINE=InnoDB;

-- 只插入尚不存在的示例编号。再次运行时保留已有商品的库存和价格。
INSERT INTO product (id, name, stock, price)
SELECT 1, '机械键盘', 10, 199.90
WHERE NOT EXISTS (SELECT 1 FROM product WHERE id = 1);

INSERT INTO product (id, name, stock, price)
SELECT 2, '无线鼠标', 5, 79.90
WHERE NOT EXISTS (SELECT 1 FROM product WHERE id = 2);

INSERT INTO product (id, name, stock, price)
SELECT 3, '薄膜键盘', 8, 49.90
WHERE NOT EXISTS (SELECT 1 FROM product WHERE id = 3);

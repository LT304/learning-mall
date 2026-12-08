-- 一次结算对应一条订单，每种商品对应一条订单明细。
USE learning_mall;

CREATE TABLE IF NOT EXISTS mall_order (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    total_amount DECIMAL(19, 2) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_mall_order_user FOREIGN KEY (user_id) REFERENCES mall_user(id),
    CONSTRAINT chk_mall_order_total CHECK (total_amount >= 0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS mall_order_item (
    order_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    -- 保存下单时的商品名称和单价，供以后查看历史订单。
    product_name VARCHAR(100) NOT NULL,
    unit_price DECIMAL(19, 2) NOT NULL,
    quantity INT NOT NULL,
    CONSTRAINT chk_mall_order_item_price CHECK (unit_price >= 0),
    CONSTRAINT chk_mall_order_item_quantity CHECK (quantity > 0),

    -- TODO 1：用订单编号和商品编号组成联合主键，订单编号放在前面。
       PRIMARY KEY (order_id,product_id),
    -- TODO 2：添加两个外键，将订单编号关联到订单表的主键，将商品编号关联到商品表的主键。
    -- 参考上面的用户外键，或 04-cart-item.sql。
    -- 各项之间用逗号分隔，最后一个外键后面直接闭合建表括号。
    CONSTRAINT fk_mall_item_order FOREIGN KEY (order_id) REFERENCES mall_order(id),
     CONSTRAINT fk_mall_item_product FOREIGN KEY (product_id) REFERENCES product(id)
) ENGINE=InnoDB;

SHOW CREATE TABLE mall_order_item;

-- 购物车练习：每行保存某个用户选中的一件商品及购买数量。
USE learning_mall;

CREATE TABLE IF NOT EXISTS cart_item (
    user_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    quantity INT NOT NULL,

    CONSTRAINT fk_cart_item_user FOREIGN KEY (user_id) REFERENCES mall_user(id),
    CONSTRAINT fk_cart_item_product FOREIGN KEY (product_id) REFERENCES product(id),
    CONSTRAINT chk_cart_item_quantity CHECK (quantity > 0),

    -- TODO（购物车）：补一个联合主键，让同一用户的同一商品只出现一行。
    -- 提示：PRIMARY KEY (第一列, 第二列)。在括号结束前的最后一项后面不加标点。
PRIMARY KEY(user_id,product_id)
) ENGINE=InnoDB;

-- PRIMARY 应有两行，依次对应 user_id 和 product_id。
SHOW INDEX FROM cart_item WHERE Key_name = 'PRIMARY';

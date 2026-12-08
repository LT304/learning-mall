-- 给订单增加状态。旧订单可能没有扣过库存，标记为 LEGACY。
-- 新订单由下单接口写入 PLACED。只有 PLACED 的订单可取消并归还库存。
USE learning_mall;

ALTER TABLE mall_order
    ADD COLUMN status VARCHAR(16) NOT NULL DEFAULT 'LEGACY',
    ADD CONSTRAINT chk_mall_order_status CHECK (status IN ('LEGACY', 'PLACED', 'CANCELLED'));

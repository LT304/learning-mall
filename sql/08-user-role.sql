-- 已有 learning_mall 数据库升级一次。使用 init.sql 新建的库已有此列。
USE learning_mall;

ALTER TABLE mall_user
    ADD COLUMN account_role VARCHAR(16) NOT NULL DEFAULT 'CUSTOMER',
    ADD CONSTRAINT chk_mall_user_role CHECK (account_role IN ('CUSTOMER', 'ADMIN'));

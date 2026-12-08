-- 给已有的商品表添加单价，供后续结算使用。
USE learning_mall;

-- TODO 1：用 ALTER TABLE 给 product 表添加 price 列。
-- 类型用 DECIMAL(10, 2)，暂时允许 NULL，让旧的商品新增接口仍可写入。
-- 可以参考 02-product-auto-increment.sql 的 ALTER TABLE，这次使用 ADD COLUMN。
ALTER TABLE product ADD COLUMN price DECIMAL(10, 2) NULL;


-- TODO 2：用 UPDATE 给三个示例商品设置单价。
-- 编号 1：机械键盘 199.90；编号 2：无线鼠标 79.90；编号 3：薄膜键盘 49.90。
-- 每条 UPDATE 都用 WHERE id = 对应编号。
UPDATE product SET price = 199.90 WHERE id=1;
UPDATE product SET price = 79.90  WHERE id=2;
UPDATE product SET price = 49.90  WHERE id=3;
SELECT id, name, price FROM product ORDER BY id;

-- 第一步：给商品增加上架状态。
USE learning_mall;

-- TODO 1：用 ALTER TABLE 给 product 表增加 listed 字段。
-- 字段类型用 BOOLEAN，不能为空，默认值设为 TRUE。
-- TRUE 表示上架，FALSE 表示下架。
-- 可以参考同目录 06-product-price.sql 的 ALTER TABLE 写法。
ALTER TABLE product ADD COLUMN listed BOOLEAN  DEFAULT TRUE NOT NULL;

-- 写完上面的语句后，可以用这条查询检查现有商品的上架状态。
SELECT id, name, listed FROM product ORDER BY id;

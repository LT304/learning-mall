-- 升级上次建好的学习数据库，让 MySQL 为新增商品自动分配 id。
USE learning_mall;

ALTER TABLE product MODIFY COLUMN id BIGINT NOT NULL AUTO_INCREMENT;

-- 查看 id 行，Extra 列应显示 auto_increment。
SHOW COLUMNS FROM product LIKE 'id';

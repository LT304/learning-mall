-- 新增商品练习。整个脚本要在同一个 MySQL 连接里运行。
USE learning_mall;
START TRANSACTION;

-- TODO 1 写一条 INSERT，新增名为「自增练习商品」、库存为 5 的商品。
-- 只填写 name 和 stock，让 MySQL 给 id 分配编号。
INSERT INTO product (name, stock)
VALUES ('自增练习商品', 5);

-- TODO 2 用 SELECT 查出刚插入的商品，返回 id、name、stock。
-- WHERE 里用 LAST_INSERT_ID() 拿到这个连接刚生成的编号。
SELECT id, name, stock
FROM product
WHERE id = LAST_INSERT_ID();

-- 核对查询结果后，撤销这次练习插入。
ROLLBACK;

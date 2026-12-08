-- 第 1 次数据库练习：只在自己的 learning_mall 学习数据库中执行。
-- 请先完成 TODO，再在 MySQL 命令行使用 source 执行本文件。
-- INSERT 部分只执行一次；重复执行会因商品主键重复而报错。

-- 1. 创建学习用数据库，并选择它。
CREATE DATABASE IF NOT EXISTS learning_mall CHARACTER SET utf8mb4;
USE learning_mall;

-- 2. 创建商品表，每一行代表一件商品。
-- BIGINT 对应 Java long；VARCHAR 保存文字；INT 对应 Java int。
-- PRIMARY KEY 表示唯一标识；NOT NULL 表示必须提供值。
CREATE TABLE IF NOT EXISTS product (
    id BIGINT PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    stock INT NOT NULL
);

-- 3. 保存示例商品：列名顺序与 VALUES 中的数据顺序一一对应。
INSERT INTO product (id, name, stock) VALUES (1, '机械键盘', 10);
INSERT INTO product (id, name, stock) VALUES (2, '无线鼠标', 5);

-- 第三件商品：编号 3，名称 '薄膜键盘'，库存 8。
-- 仿照上面的写法：列名顺序 (id, name, stock) 与 VALUES 里的值一一对应。
INSERT INTO product (id, name, stock) VALUES (3, '薄膜键盘', 8);


-- 4. 查询所有商品，按编号排序；完成后应有 3 行。
SELECT id, name, stock FROM product ORDER BY id;

-- 5. 按编号查询商品，对应接口 /products/2 的数据需求。
SELECT id, name, stock FROM product WHERE id = 2;
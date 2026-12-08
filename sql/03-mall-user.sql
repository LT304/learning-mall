-- 用户注册练习：用一张表保存商城账户。
USE learning_mall;

CREATE TABLE IF NOT EXISTS mall_user (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,

    -- 用户名只能使用一次。补好这一行，然后执行脚本。
    /* TODO（用户注册）：写一个 UNIQUE 约束，让用户名不能重复。 */
    UNIQUE(username)
);

-- 找到 Column_name 为 username 的行。Non_unique 为 0 表示该索引要求唯一。
SHOW INDEX FROM mall_user;

package com.example.mall;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

@Repository
public class UserRepository {

    private final String url;
    private final String username;
    private final String password;

    public UserRepository(@Value("${mall.db.url}") String url,
                          @Value("${mall.db.username}") String username,
                          @Value("${mall.db.password}") String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }

    // 登录要读取密码哈希，所以用一个只在内部传递的类型。
    record Account(long id, String username, String passwordHash) {
    }

    public Account findByUsername(String accountName) {
        String sql = "SELECT id, username, password_hash FROM mall_user WHERE username = ?";
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, accountName);

            try (ResultSet rows = statement.executeQuery()) {
                if (rows.next()) {
                    return new Account(rows.getLong("id"), rows.getString("username"),
                            rows.getString("password_hash"));
                }
                return null;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("查询登录用户失败", e);
        }
    }

    String findRoleById(long userId) {
        String sql = "SELECT account_role FROM mall_user WHERE id = ?";
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? rows.getString("account_role") : null;
            }
        } catch (SQLException error) {
            throw new IllegalStateException("查询用户权限失败", error);
        }
    }

    public RegisteredUser insert(String accountName, String passwordHash) {
        String sql = "INSERT INTO mall_user (username, password_hash) VALUES (?, ?)";
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, accountName);
            statement.setString(2, passwordHash);
            statement.executeUpdate();

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    return new RegisteredUser(keys.getLong(1), accountName);
                }
                throw new IllegalStateException("注册后未取得用户编号");
            }
        } catch (SQLException e) {
            // MySQL 1062 表示唯一约束冲突。当前插入由数据库分配 id，冲突来自用户名。
            if (e.getErrorCode() == 1062) {
                return null;
            }
            throw new IllegalStateException("保存用户失败", e);
        }
    }
}

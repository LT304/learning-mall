package com.example.mall;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

@Repository
public class CartRepository {

    private final String url;
    private final String username;
    private final String password;

    public CartRepository(@Value("${mall.db.url}") String url,
                          @Value("${mall.db.username}") String username,
                          @Value("${mall.db.password}") String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }

    public boolean addItem(long userId, long productId, int quantity) {
        // SELECT 找到商品才插入。联合主键已存在时，把这次的购买数量加到原来的数量上。
        String sql = """
                INSERT INTO cart_item (user_id, product_id, quantity)
                SELECT ?, p.id, ? FROM product AS p WHERE p.id = ?
                ON DUPLICATE KEY UPDATE quantity = cart_item.quantity + ?
                """;

        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.setInt(2, quantity);
            statement.setLong(3, productId);
            statement.setInt(4, quantity);

            return statement.executeUpdate() > 0;
        } catch (SQLException error) {
            if (error.getErrorCode() == 1264) {
                throw new QuantityLimitExceededException(error);
            }
            throw new IllegalStateException("加入购物车失败", error);
        }
    }

    static class QuantityLimitExceededException extends RuntimeException {
        QuantityLimitExceededException(SQLException cause) {
            super("购物车数量超过上限", cause);
        }
    }

    public boolean updateQuantity(long userId, long productId, int quantity) {
        String sql = "UPDATE cart_item SET quantity = ? WHERE user_id =? AND product_id = ?";

        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, quantity);
            statement.setLong(2, userId);
            statement.setLong(3, productId);
            return statement.executeUpdate() > 0;
        } catch (SQLException error) {
            throw new IllegalStateException("修改购物车数量失败", error);
        }
    }

    public boolean removeItem(long userId, long productId) {
        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            return removeItem(connection, userId, productId);
        } catch (SQLException error) {
            throw new IllegalStateException("移除购物车商品失败", error);
        }
    }

    boolean removeItem(Connection connection, long userId, long productId) throws SQLException {
        String sql = "DELETE FROM cart_item WHERE user_id = ? AND product_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.setLong(2, productId);
            return statement.executeUpdate() > 0;
        }
    }

    public void clearByUserId(long userId) {
        // TODO（清空购物车）：编写 DELETE 语句，用登录用户编号筛选要删除的行。
        // 参考上面的 removeItem：准备 SQL、绑定 userId、执行 executeUpdate()。
        String sql = "DELETE FROM cart_item WHERE user_id = ?";
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.executeUpdate();
        } catch (SQLException error) {
            throw new IllegalStateException("移除购物车商品失败", error);
        }
    }


    public List<CheckoutPreview.Item> findCheckoutItems(long userId) {
        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            return findCheckoutItems(connection, userId, false);
        } catch (SQLException error) {
            throw new IllegalStateException("查询结算商品失败", error);
        }
    }

    List<CheckoutPreview.Item> findCheckoutItemsForUpdate(Connection connection, long userId) throws SQLException {
        return findCheckoutItems(connection, userId, true);
    }

    private List<CheckoutPreview.Item> findCheckoutItems(Connection connection, long userId, boolean lockRows)
            throws SQLException {
        String sql = """
                SELECT c.product_id, p.name AS product_name, p.price, c.quantity
                FROM cart_item AS c
                JOIN product AS p ON p.id = c.product_id
                WHERE c.user_id = ?
                ORDER BY c.product_id
                """;
        if (lockRows) {
            sql += "FOR UPDATE";
        }

        List<CheckoutPreview.Item> items = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    items.add(new CheckoutPreview.Item(rows.getLong("product_id"),
                            rows.getString("product_name"), rows.getBigDecimal("price"), rows.getInt("quantity")));
                }
            }
        }
        return items;
    }

    public List<CartItem> findByUserId(long userId) {
        // 数量在购物车表中，名称在商品表中，通过商品编号把两张表连起来。
        String sql = """
                SELECT c.product_id, p.name AS product_name, c.quantity
                FROM cart_item AS c
                JOIN product AS p ON p.id = c.product_id
                WHERE c.user_id = ?
                ORDER BY c.product_id
                """;

        List<CartItem> items = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    long productId = rows.getLong("product_id");
                    String productName = rows.getString("product_name");
                    int quantity = rows.getInt("quantity");

                    CartItem item = new CartItem(productId, productName, quantity);
                    items.add(item);
                }
            }
        } catch (SQLException error) {
            throw new IllegalStateException("查询购物车失败", error);
        }
        return items;
    }
}

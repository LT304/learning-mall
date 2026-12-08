package com.example.mall;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Repository
public class OrderRepository {

    private final String url;
    private final String username;
    private final String password;

    public OrderRepository(@Value("${mall.db.url}") String url,
                           @Value("${mall.db.username}") String username,
                           @Value("${mall.db.password}") String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }

    public List<OrderSummary> findByUserId(long userId) {
        // 查询 mall_order 的 id、total_amount 和 created_at，用 user_id = ? 筛选。
        // 按 created_at 降序排列，同一时间用 id 降序排列。
        // 参考 CartRepository.findByUserId，使用 openConnection() 并绑定 userId。
        // 逐行创建 OrderSummary，再加入列表。时间用 rows.getObject("created_at", LocalDateTime.class)。
       String sql = "SELECT id, total_amount, created_at, status FROM mall_order WHERE user_id=? ORDER BY created_at DESC , id DESC";
        List<OrderSummary> orders = new ArrayList<>();
        try (Connection connection = openConnection();
            PreparedStatement statement = connection.prepareStatement(sql) ){
            statement.setLong(1,userId);
           try (ResultSet rows = statement.executeQuery() ){
               while (rows.next()){
                   long orderId = rows.getLong("id");
                   BigDecimal totalAmount = rows.getBigDecimal("total_amount");
                   LocalDateTime createdAt = rows.getObject("created_at", LocalDateTime.class);
                   orders.add(new OrderSummary(orderId, totalAmount, createdAt, rows.getString("status")));

               }
           }
       }catch (SQLException error) {
            throw new IllegalStateException("查询订单失败", error);
        }

        return orders;
    }

    public OrderDetail findDetail(long userId, long orderId) {
        // 同时匹配订单编号和当前用户，只读取属于该用户的订单。
        String sql = "SELECT total_amount, created_at, status FROM mall_order WHERE id = ? AND user_id = ?";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, orderId);
            statement.setLong(2, userId);

            BigDecimal totalAmount;
            LocalDateTime createdAt;
            String status;
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    return null;
                }
                totalAmount = rows.getBigDecimal("total_amount");
                createdAt = rows.getObject("created_at", LocalDateTime.class);
                status = rows.getString("status");
            }
            List<OrderDetail.Item> items = findOrderItems(connection, orderId);
            return new OrderDetail(orderId, totalAmount, createdAt, status, items);
        } catch (SQLException error) {
            throw new IllegalStateException("查询订单详情失败", error);
        }
    }

    private List<OrderDetail.Item> findOrderItems(Connection connection, long orderId) throws SQLException {
        List<OrderDetail.Item> items = new ArrayList<>();
        String sql = "SELECT product_id,product_name,unit_price,quantity FROM mall_order_item WHERE order_id=? ORDER BY product_id ASC";

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, orderId);

            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    long productId = rows.getLong("product_id");
                    String productName = rows.getString("product_name");
                    BigDecimal unitPrice = rows.getBigDecimal("unit_price");
                    int quantity = rows.getInt("quantity");

                    OrderDetail.Item item = new OrderDetail.Item(
                            productId, productName, unitPrice, quantity
                    );
                    items.add(item);
                }
            }
        }
        return items;
    }

    List<OrderDetail.Item> cancel(long userId, long orderId) {
        try (Connection connection = openConnection()) {
            connection.setAutoCommit(false);
            try {
                String status = lockOrderStatus(connection, userId, orderId);
                if (status == null) {
                    connection.rollback();
                    return null;
                }
                if (!"PLACED".equals(status)) {
                    throw new CancellationRejectedException("只有已下单的订单可以取消");
                }

                markCancelled(connection, userId, orderId);

                List<OrderDetail.Item> items = findOrderItems(connection, orderId);
                for (OrderDetail.Item item : items) {
                    restoreStock(connection, item);
                }

                connection.commit();
                return items;
            } catch (SQLException | RuntimeException error) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackError) {
                    error.addSuppressed(rollbackError);
                }
                throw error;
            }
        } catch (SQLException error) {
            throw new IllegalStateException("取消订单失败", error);
        }
    }

    private String lockOrderStatus(Connection connection, long userId, long orderId) throws SQLException {
        // FOR UPDATE 会把这行锁到事务结束，让同一订单的两个取消请求依次执行。
        String sql = "SELECT status FROM mall_order WHERE id = ? AND user_id = ? FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, orderId);
            statement.setLong(2, userId);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? rows.getString("status") : null;
            }
        }
    }

    private void markCancelled(Connection connection, long userId, long orderId) throws SQLException {
        String sql = "UPDATE mall_order SET status = 'CANCELLED' WHERE id = ? AND user_id = ? AND status = 'PLACED'";
       try(PreparedStatement statement = connection.prepareStatement(sql)){
           statement.setLong(1,orderId);
           statement.setLong(2,userId);
           if(statement.executeUpdate()!=1){
               throw  new  CancellationRejectedException("无法取消订单");
           }
       }
    }

    private void restoreStock(Connection connection, OrderDetail.Item item) throws SQLException {
        String sql = "UPDATE product SET stock = stock + ? WHERE id = ? AND stock <= 2147483647 - ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, item.quantity());
            statement.setLong(2, item.productId());
            statement.setInt(3, item.quantity());
            if (statement.executeUpdate() != 1) {
                throw new CancellationRejectedException("无法归还商品库存");
            }
        }
    }

    static final class CancellationRejectedException extends RuntimeException {
        CancellationRejectedException(String message) {
            super(message);
        }
    }

    Connection openConnection() throws SQLException {
        return DriverManager.getConnection(url, username, password);
    }

    CreatedOrder create(Connection connection, long userId, CheckoutPreview checkout) throws SQLException {
        long orderId = insertOrder(connection, userId, checkout.totalAmount());
        for (CheckoutPreview.Item item : checkout.items()) {
            insertOrderItem(connection, orderId, item);
        }
        return new CreatedOrder(orderId, checkout.totalAmount());
    }

    CheckoutPreview.Item findProductForPurchase(Connection connection, long productId, int quantity)
            throws SQLException {
        // 读取数据库里的商品和单价，锁住这一行直到下单事务结束。
        String sql = "SELECT id, name, price FROM product WHERE id = ? FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, productId);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    return null;
                }
                return new CheckoutPreview.Item(rows.getLong("id"), rows.getString("name"),
                        rows.getBigDecimal("price"), quantity);
            }
        }
    }

    boolean deductStock(Connection connection, long productId, int quantity) throws SQLException {
        // TODO（下单扣库存）：用传进来的连接准备并执行一条 UPDATE。
        // 对 product 表的 stock 做减法，用 id 定位商品，并要求当前 stock 大于等于购买数量。
        // 按 SQL 中问号的顺序绑定参数。更新一行返回 true，更新零行返回 false。
      String sql = "UPDATE product SET stock = stock - ? WHERE id = ? AND stock >= ?";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setInt(1,quantity);
            statement.setLong(2,productId);
            statement.setInt(3,quantity);
         int updatedRows = statement.executeUpdate();
         return  updatedRows == 1;
        }

    }


    private long insertOrder(Connection connection, long userId, BigDecimal totalAmount) throws SQLException {
        String sql = "INSERT INTO mall_order (user_id, total_amount, status) VALUES (?, ?, 'PLACED')";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            // TODO 1：绑定用户编号和总金额。整数编号用 setLong，金额用 setBigDecimal。
             statement.setLong(1,userId);
             statement.setBigDecimal(2,totalAmount);
            if (statement.executeUpdate() != 1) {
                throw new IllegalStateException("写入订单失败");
            }

            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
                throw new IllegalStateException("写入订单后未取得订单编号");
            }
        }
    }

    private void insertOrderItem(Connection connection, long orderId, CheckoutPreview.Item item)
            throws SQLException {
        // TODO 2：参考上面的 INSERT，自己写明细 SQL、绑定参数并调用 executeUpdate()。
        // 表名 mall_order_item，列依次为 order_id、product_id、product_name、unit_price、quantity。
        // 用方法参数 connection 准备 SQL，在 try (...) 中管理 PreparedStatement。
        String sql = "INSERT INTO mall_order_item(order_id,product_id,product_name,unit_price,quantity)VALUES(?,?,?,?,?)" ;
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)){
            statement.setLong(1,orderId);
            statement.setLong(2,item.productId());
            statement.setString(3,item.productName());
            statement.setBigDecimal(4,item.unitPrice());
            statement.setInt(5,item.quantity());
            statement.executeUpdate();


    }
    }
}

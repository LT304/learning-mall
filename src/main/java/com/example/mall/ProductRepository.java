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
import java.util.ArrayList;

// 专门负责和数据库打交道的一层。
// Controller 不碰 SQL，Service 只写业务逻辑，真正的查询都在这里。
@Repository
public class ProductRepository {

    // 数据库地址、用户名、密码从 application.properties 读取。
    // @Value("${键名}") 表示：把配置文件里这个键的值传进来。
    private final String url;
    private final String username;
    private final String password;

    public ProductRepository(@Value("${mall.db.url}") String url,
                             @Value("${mall.db.username}") String username,
                             @Value("${mall.db.password}") String password) {
        this.url = url;
        this.username = username;
        this.password = password;
    }

    // 按编号查询一件商品；查不到返回 null。
    public Product findById(long id) {
        // 问号 ? 是占位符，真正的值用 setLong 填进去，这样写能防止 SQL 注入。
        String sql = "SELECT id, name, stock, price, EXISTS(SELECT 1 FROM product_image WHERE product_id = product.id) AS has_image FROM product WHERE id = ?";

        // try ( ... ) 叫 try-with-resources：代码块结束后自动关闭连接，不会漏关。
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {

            // 第 1 个问号填入 id。
            statement.setLong(1, id);

            // executeQuery 用来执行 SELECT，返回的是“结果表”。
            try (ResultSet resultSet = statement.executeQuery()) {
                // next() 把指针移到下一行；有行返回 true，没有行返回 false。
                if (resultSet.next()) {
                    return toProduct(resultSet);
                }
                return null;
            }
        } catch (SQLException e) {
            // 数据库出错时不把异常细节直接抛给浏览器，统一包装成运行时异常。
            throw new IllegalStateException("查询商品失败", e);
        }
    }

    // 按名称模糊查询：SQL 里的 LIKE 配合 % 通配符，%键盘% 表示名称里包含“键盘”。
    public ArrayList<Product> search(String keyword) {
        String sql = "SELECT id, name, stock, price, EXISTS(SELECT 1 FROM product_image WHERE product_id = product.id) AS has_image FROM product WHERE name LIKE ? ORDER BY id";

        ArrayList<Product> products = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {

            // 把关键词包在两个 % 之间，再填进占位符。
            statement.setString(1, "%" + keyword + "%");

            try (ResultSet resultSet = statement.executeQuery()) {
                // 结果可能有多行，所以用 while 一行一行读。
                while (resultSet.next()) {
                    products.add(toProduct(resultSet));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("搜索商品失败", e);
        }
        return products;
    }

    // 练习 1（改库存）答案：和上面的 search 结构一样，只有三处不同——SQL 是 UPDATE、
    // 要填两个参数、执行用 executeUpdate() 拿"改了几行"。
    public int updateStock(long id, int stock) {
        String sql = "UPDATE product SET stock = ? WHERE id = ?";
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, stock);
            statement.setLong(2, id);
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("修改库存失败", e);
        }

    }

    public int updatePrice(long id, BigDecimal price) {
        // TODO（商品改价）：替换整行 throw，参考上面的 updateStock。
        // 写一条 UPDATE，将 product 表中指定 id 的 price 改为新单价。
        // 用 setBigDecimal 绑定第 1 个问号，用 setLong 绑定第 2 个问号。
        // 返回 executeUpdate() 的行数，SQL 异常可以沿用 updateStock 的处理。
        String sql = "UPDATE product SET price=? WHERE id=?";
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)){
            statement.setBigDecimal(1,price);
            statement.setLong(2,id);
            return statement.executeUpdate();
        }
    catch (SQLException e){
            throw new IllegalStateException("修改商品价格失败",e);
    }
    }



    public int updateListed(long id, boolean listed) {
        // TODO（商品上架和下架）：参考上面的 updatePrice，替换下面这行 throw。
        // 写 UPDATE 修改指定商品的 listed，记得用 WHERE 限定商品 id。
        // 用 setBoolean 绑定上架状态，用 setLong 绑定商品 id，返回 executeUpdate() 的结果。
        String sql = "UPDATE product SET listed=? WHERE id =?";
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBoolean(1, listed);
            statement.setLong(2, id);
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("商品上架失败", e);
        }
    }

    public int deleteById(long id) {
        String sql = "DELETE FROM product WHERE id = ?";
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            return statement.executeUpdate();
        } catch (SQLException error) {
            // 1451 表示仍有其他表的外键引用这条记录。
            if (error.getErrorCode() == 1451) {
                throw new ProductInUseException(error);
            }
            throw new IllegalStateException("删除商品失败", error);
        }
    }

    static final class ProductInUseException extends RuntimeException {
        ProductInUseException(SQLException cause) {
            super(cause);
        }
    }

    // INSERT 保存一行商品，MySQL 为 id 自动分配编号。
    public Product insert(String name, int stock, BigDecimal price) {
        String sql = "INSERT INTO product (name, stock, price) VALUES (?, ?, ?)";
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            statement.setString(1, name);
            statement.setInt(2, stock);
            statement.setBigDecimal(3, price);
            statement.executeUpdate();

            // 取回 MySQL 刚生成的 id，再组装成商品对象。
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (keys.next()) {
                    long id = keys.getLong(1);
                    return new Product(id, name, stock, price);
                }
                throw new IllegalStateException("新增商品后未取得商品编号");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("新增商品失败", e);
        }
    }

    public ArrayList<Product> findAll() {
        String sql = "SELECT id, name, stock, price, EXISTS(SELECT 1 FROM product_image WHERE product_id = product.id) AS has_image FROM product ORDER BY id ASC";
        ArrayList<Product> products = new ArrayList<>();

        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {

            while (resultSet.next()) {
             Product product= toProduct(resultSet);
              products.add(product);
            }

        } catch (SQLException e) {
            throw new IllegalStateException("查询商品列表失败", e);
        }
        return products;
    }

    public ArrayList<Product> findPage(int page, int size) {
        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            return findPage(connection, page, size);
        } catch (SQLException e) {
            throw new IllegalStateException("查询分页商品失败", e);
        }
    }

    public ProductPage findPageWithTotal(int page, int size) {
        try (Connection connection = DriverManager.getConnection(url, username, password)) {
            // 两条查询放在同一个事务里，读取同一份数据快照。
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            try {
                long total = countAll(connection);
                ArrayList<Product> items = findPage(connection, page, size);
                connection.commit();
                return new ProductPage(page, size, total, items);
            } catch (SQLException e) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackError) {
                    e.addSuppressed(rollbackError);
                }
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("查询商品分页和总数失败", e);
        }
    }

    private long countAll(Connection connection) throws SQLException {
        // 用 COUNT(*)，只需取回一行一列，不需要 LIMIT、OFFSET 或 ORDER BY。
        String sql = "SELECT COUNT(*) FROM product";

        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            resultSet.next();
            return resultSet.getLong(1);
        }
    }

    private ArrayList<Product> findPage(Connection connection, int page, int size) throws SQLException {
        // 页码从 1 开始。第 1 页跳过 0 行，每往后一页就多跳过 size 行。
        // 用 1L 参与计算，让乘法使用 long，避免页码很大时 int 溢出。
        long offset = (page - 1L) * size;

        String sql = "SELECT id, name, stock, price, EXISTS(SELECT 1 FROM product_image WHERE product_id = product.id) AS has_image FROM product ORDER BY id ASC LIMIT ? OFFSET ?";
        ArrayList<Product> products = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, size);
            statement.setLong(2, offset);

            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    Product product = toProduct(resultSet);
                    products.add(product);
                }
            }
        }
        return products;
    }

    record ProductImage(String contentType, byte[] data) {
    }

    ProductImage findImage(long id) {
        String sql = "SELECT content_type, image_data FROM product_image WHERE product_id = ?";
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() ? new ProductImage(rows.getString(1), rows.getBytes(2)) : null;
            }
        } catch (SQLException error) {
            throw new IllegalStateException("读取商品照片失败", error);
        }
    }

    boolean saveImage(long id, ProductImage image) {
        String sql = """
                INSERT INTO product_image (product_id, content_type, image_data) VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE content_type = ?, image_data = ?
                """;
        try (Connection connection = DriverManager.getConnection(url, username, password);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, id);
            statement.setString(2, image.contentType());
            statement.setBytes(3, image.data());
            statement.setString(4, image.contentType());
            statement.setBytes(5, image.data());
            statement.executeUpdate();
            return true;
        } catch (SQLException error) {
            if (error.getErrorCode() == 1452) {
                return false;
            }
            throw new IllegalStateException("保存商品照片失败", error);
        }
    }

    private Product toProduct(ResultSet resultSet) throws SQLException {
        long id = resultSet.getLong("id");
        String name = resultSet.getString("name");
        int stock = resultSet.getInt("stock");
        return new Product(id, name, stock, resultSet.getBigDecimal("price"), resultSet.getBoolean("has_image"));
    }
}

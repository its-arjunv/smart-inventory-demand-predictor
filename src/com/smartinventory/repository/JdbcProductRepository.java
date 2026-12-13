package com.smartinventory.repository;

import com.smartinventory.database.DatabaseConnection;
import com.smartinventory.exception.DuplicateEntityException;
import com.smartinventory.exception.StorageException;
import com.smartinventory.exception.ValidationException;
import com.smartinventory.model.Product;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * MySQL 8 JDBC implementation of ProductRepository.
 * All queries use PreparedStatement parameter binding and try-with-resources.
 */
public class JdbcProductRepository implements ProductRepository {

    private static final String SQL_FIND_ALL =
            "SELECT product_id, product_name, category, current_stock, min_stock, unit_price, supplier_name "
                    + "FROM products ORDER BY product_id ASC";

    private static final String SQL_FIND_BY_ID =
            "SELECT product_id, product_name, category, current_stock, min_stock, unit_price, supplier_name "
                    + "FROM products WHERE product_id = ?";

    private static final String SQL_EXISTS_BY_ID =
            "SELECT 1 FROM products WHERE product_id = ?";

    private static final String SQL_SEARCH =
            "SELECT product_id, product_name, category, current_stock, min_stock, unit_price, supplier_name "
                    + "FROM products "
                    + "WHERE LOWER(product_id) LIKE ? OR LOWER(product_name) LIKE ? OR LOWER(category) LIKE ? "
                    + "ORDER BY product_id ASC";

    private static final String SQL_INSERT =
            "INSERT INTO products "
                    + "(product_id, product_name, category, current_stock, min_stock, unit_price, supplier_name) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)";

    private static final String SQL_UPSERT =
            "INSERT INTO products "
                    + "(product_id, product_name, category, current_stock, min_stock, unit_price, supplier_name) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE "
                    + "product_name = VALUES(product_name), category = VALUES(category), "
                    + "current_stock = VALUES(current_stock), min_stock = VALUES(min_stock), "
                    + "unit_price = VALUES(unit_price), supplier_name = VALUES(supplier_name)";

    private static final String SQL_UPDATE =
            "UPDATE products "
                    + "SET product_name = ?, category = ?, current_stock = ?, min_stock = ?, "
                    + "unit_price = ?, supplier_name = ? "
                    + "WHERE product_id = ?";

    private static final String SQL_DELETE =
            "DELETE FROM products WHERE product_id = ?";

    private static final String SQL_FIND_IDS_BY_PREFIX =
            "SELECT product_id FROM products WHERE product_id LIKE ?";

    private final DatabaseConnection dbConnection;

    public JdbcProductRepository(DatabaseConnection dbConnection) {
        this.dbConnection = dbConnection;
    }

    @Override
    public List<Product> findAll() {
        List<Product> products = new ArrayList<>();
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_FIND_ALL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                products.add(mapRow(rs));
            }
            return products;
        } catch (SQLException e) {
            throw new StorageException("Failed to load products from MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public Optional<Product> findById(String id) {
        if (id == null || id.trim().isEmpty()) {
            return Optional.empty();
        }
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_FIND_BY_ID)) {
            ps.setString(1, id.trim().toUpperCase());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(mapRow(rs));
                }
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new StorageException("Failed to fetch product '" + id + "' from MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public boolean existsById(String productId) {
        if (productId == null || productId.trim().isEmpty()) {
            return false;
        }
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_EXISTS_BY_ID)) {
            ps.setString(1, productId.trim().toUpperCase());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new StorageException("Failed to check product existence: " + e.getMessage(), e);
        }
    }

    @Override
    public List<Product> search(String keyword) {
        List<Product> results = new ArrayList<>();
        String pattern = "%" + keyword.trim().toLowerCase() + "%";
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_SEARCH)) {
            ps.setString(1, pattern);
            ps.setString(2, pattern);
            ps.setString(3, pattern);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    results.add(mapRow(rs));
                }
            }
            return results;
        } catch (SQLException e) {
            throw new StorageException("Failed to search products in MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public void insert(Product product) {
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_INSERT)) {
            bindProductFields(ps, product);
            ps.executeUpdate();
        } catch (SQLException e) {
            if (isDuplicateKeyError(e)) {
                throw new DuplicateEntityException("Product ID '" + product.getProductId() + "' already exists.");
            }
            throw new StorageException("Failed to insert product '" + product.getProductId() + "': " + e.getMessage(), e);
        }
    }

    @Override
    public boolean update(Product product) {
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_UPDATE)) {
            ps.setString(1, product.getName());
            ps.setString(2, product.getCategory());
            ps.setInt(3, product.getCurrentStock());
            ps.setInt(4, product.getMinStock());
            ps.setBigDecimal(5, product.getUnitPrice());
            ps.setString(6, product.getSupplierName());
            ps.setString(7, product.getProductId());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new StorageException("Failed to update product '" + product.getProductId() + "': " + e.getMessage(), e);
        }
    }

    @Override
    public boolean deleteById(String productId) {
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_DELETE)) {
            ps.setString(1, productId.trim().toUpperCase());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            // MySQL error 1451: Cannot delete or update a parent row (foreign key constraint)
            if (e.getErrorCode() == 1451) {
                throw new ValidationException(
                        "Cannot delete product '" + productId
                                + "' because sales history exists for it (foreign key constraint).");
            }
            throw new StorageException("Failed to delete product '" + productId + "': " + e.getMessage(), e);
        }
    }

    @Override
    public void saveAll(List<Product> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        try (Connection conn = dbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(SQL_UPSERT)) {
                for (Product p : items) {
                    bindProductFields(ps, p);
                    ps.addBatch();
                }
                ps.executeBatch();
                conn.commit();
            } catch (SQLException e) {
                rollbackQuietly(conn, e);
                throw new StorageException("Failed to save product batch to MySQL: " + e.getMessage(), e);
            } finally {
                restoreAutoCommit(conn);
            }
        } catch (SQLException e) {
            throw new StorageException("Database error while saving products: " + e.getMessage(), e);
        }
    }

    @Override
    public int findMaxNumericId(String prefix) {
        int max = 0;
        String upperPrefix = prefix.toUpperCase();
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_FIND_IDS_BY_PREFIX)) {
            ps.setString(1, upperPrefix + "%");
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String id = rs.getString("product_id");
                    if (id != null && id.toUpperCase().startsWith(upperPrefix)) {
                        try {
                            int num = Integer.parseInt(id.substring(upperPrefix.length()));
                            max = Math.max(max, num);
                        } catch (NumberFormatException ignored) {
                            // Ignore custom non-numeric IDs
                        }
                    }
                }
            }
            return max;
        } catch (SQLException e) {
            throw new StorageException("Failed to compute next product ID sequence: " + e.getMessage(), e);
        }
    }

    private void bindProductFields(PreparedStatement ps, Product product) throws SQLException {
        ps.setString(1, product.getProductId());
        ps.setString(2, product.getName());
        ps.setString(3, product.getCategory());
        ps.setInt(4, product.getCurrentStock());
        ps.setInt(5, product.getMinStock());
        ps.setBigDecimal(6, product.getUnitPrice());
        ps.setString(7, product.getSupplierName());
    }

    private Product mapRow(ResultSet rs) throws SQLException {
        return new Product(
                rs.getString("product_id"),
                rs.getString("product_name"),
                rs.getString("category"),
                rs.getInt("current_stock"),
                rs.getInt("min_stock"),
                rs.getBigDecimal("unit_price"),
                rs.getString("supplier_name")
        );
    }

    private boolean isDuplicateKeyError(SQLException e) {
        return e.getErrorCode() == 1062 || "23000".equals(e.getSQLState());
    }

    private void rollbackQuietly(Connection conn, Exception original) {
        try {
            conn.rollback();
        } catch (SQLException rollbackEx) {
            original.addSuppressed(rollbackEx);
        }
    }

    private void restoreAutoCommit(Connection conn) {
        try {
            conn.setAutoCommit(true);
        } catch (SQLException ignored) {
            // Connection is about to be closed by try-with-resources
        }
    }
}

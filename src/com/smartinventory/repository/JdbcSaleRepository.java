package com.smartinventory.repository;

import com.smartinventory.database.DatabaseConnection;
import com.smartinventory.exception.DuplicateEntityException;
import com.smartinventory.exception.EntityNotFoundException;
import com.smartinventory.exception.InsufficientStockException;
import com.smartinventory.exception.StorageException;
import com.smartinventory.model.Sale;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * MySQL 8 JDBC implementation of SaleRepository.
 * Uses explicit JDBC transactions (setAutoCommit(false), commit(), rollback())
 * when recording sales so sale insertion and stock deduction succeed or fail together.
 */
public class JdbcSaleRepository implements SaleRepository {

    private static final String SQL_LOCK_PRODUCT =
            "SELECT product_name, current_stock FROM products WHERE product_id = ? FOR UPDATE";

    private static final String SQL_INSERT_SALE =
            "INSERT INTO sales (sale_id, product_id, quantity_sold, sale_date) VALUES (?, ?, ?, ?)";

    private static final String SQL_DEDUCT_STOCK =
            "UPDATE products SET current_stock = current_stock - ? "
                    + "WHERE product_id = ? AND current_stock >= ?";

    private static final String SQL_FIND_ALL =
            "SELECT sale_id, product_id, quantity_sold, sale_date "
                    + "FROM sales ORDER BY sale_date DESC, sale_id DESC";

    private static final String SQL_FIND_PAGE =
            "SELECT sale_id, product_id, quantity_sold, sale_date "
                    + "FROM sales ORDER BY sale_date DESC, sale_id DESC LIMIT ? OFFSET ?";

    private static final String SQL_FIND_BY_ID =
            "SELECT sale_id, product_id, quantity_sold, sale_date FROM sales WHERE sale_id = ?";

    private static final String SQL_EXISTS_BY_ID =
            "SELECT 1 FROM sales WHERE sale_id = ?";

    private static final String SQL_COUNT_ALL =
            "SELECT COUNT(*) AS total_count FROM sales";

    private static final String SQL_FIND_IDS_BY_PREFIX =
            "SELECT sale_id FROM sales WHERE sale_id LIKE ?";

    private static final String SQL_UPSERT_SALE =
            "INSERT INTO sales (sale_id, product_id, quantity_sold, sale_date) VALUES (?, ?, ?, ?) "
                    + "ON DUPLICATE KEY UPDATE quantity_sold = VALUES(quantity_sold), sale_date = VALUES(sale_date)";

    private final DatabaseConnection dbConnection;

    public JdbcSaleRepository(DatabaseConnection dbConnection) {
        this.dbConnection = dbConnection;
    }

    /**
     * Records a sale and deducts product stock atomically inside a single MySQL transaction.
     * Steps:
     * 1. Turn off auto-commit (start transaction).
     * 2. Lock and read the product row (SELECT ... FOR UPDATE) to verify it exists and has enough stock.
     * 3. Insert the new sale row into sales.
     * 4. Deduct quantity_sold from products (with WHERE current_stock >= ? safety guard).
     * 5. Commit if both succeed; otherwise roll back all changes.
     */
    @Override
    public Sale recordSaleTransaction(String saleId, String productId, int quantitySold, LocalDate saleDate) {
        String normalizedProductId = productId.trim().toUpperCase();

        try (Connection conn = dbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // Step 1 & 2: Verify product exists and check available stock under row lock
                String productName;
                int availableStock;
                try (PreparedStatement lockPs = conn.prepareStatement(SQL_LOCK_PRODUCT)) {
                    lockPs.setString(1, normalizedProductId);
                    try (ResultSet rs = lockPs.executeQuery()) {
                        if (!rs.next()) {
                            throw new EntityNotFoundException(
                                    "Cannot record sale: unknown product ID '" + productId + "'.");
                        }
                        productName = rs.getString("product_name");
                        availableStock = rs.getInt("current_stock");
                    }
                }

                if (quantitySold > availableStock) {
                    throw new InsufficientStockException(String.format(
                            "Insufficient stock for %s (%s). Available: %d, Requested: %d.",
                            normalizedProductId, productName, availableStock, quantitySold));
                }

                // Step 3: Insert sale record
                try (PreparedStatement insertPs = conn.prepareStatement(SQL_INSERT_SALE)) {
                    insertPs.setString(1, saleId);
                    insertPs.setString(2, normalizedProductId);
                    insertPs.setInt(3, quantitySold);
                    insertPs.setDate(4, Date.valueOf(saleDate));
                    insertPs.executeUpdate();
                }

                // Step 4: Deduct stock safely (guard prevents negative stock at SQL level too)
                try (PreparedStatement updatePs = conn.prepareStatement(SQL_DEDUCT_STOCK)) {
                    updatePs.setInt(1, quantitySold);
                    updatePs.setString(2, normalizedProductId);
                    updatePs.setInt(3, quantitySold);
                    int updatedRows = updatePs.executeUpdate();
                    if (updatedRows != 1) {
                        throw new InsufficientStockException(
                                "Stock update failed due to insufficient stock for " + normalizedProductId + ".");
                    }
                }

                // Step 5: Both operations succeeded -> commit transaction
                conn.commit();
                return new Sale(saleId, normalizedProductId, quantitySold, saleDate);

            } catch (EntityNotFoundException | InsufficientStockException domainEx) {
                rollbackQuietly(conn, domainEx);
                throw domainEx;
            } catch (SQLException sqlEx) {
                rollbackQuietly(conn, sqlEx);
                if (sqlEx.getErrorCode() == 1062) {
                    throw new DuplicateEntityException("Sale ID '" + saleId + "' already exists.");
                }
                throw new StorageException(
                        "Sale transaction failed and was rolled back: " + sqlEx.getMessage(), sqlEx);
            } finally {
                restoreAutoCommit(conn);
            }
        } catch (SQLException connEx) {
            throw new StorageException("Database error during sale transaction: " + connEx.getMessage(), connEx);
        }
    }

    @Override
    public void insertHistoricalSale(Sale sale) {
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_INSERT_SALE)) {
            ps.setString(1, sale.getSaleId());
            ps.setString(2, sale.getProductId().trim().toUpperCase());
            ps.setInt(3, sale.getQuantitySold());
            ps.setDate(4, Date.valueOf(sale.getSaleDate()));
            ps.executeUpdate();
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                throw new DuplicateEntityException("Sale ID '" + sale.getSaleId() + "' already exists.");
            }
            if (e.getErrorCode() == 1452) {
                throw new EntityNotFoundException(
                        "Cannot insert sale '" + sale.getSaleId() + "': product ID '"
                                + sale.getProductId() + "' does not exist in products table.");
            }
            throw new StorageException("Failed to insert historical sale '" + sale.getSaleId() + "': " + e.getMessage(), e);
        }
    }

    @Override
    public List<Sale> findAll() {
        List<Sale> sales = new ArrayList<>();
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_FIND_ALL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                sales.add(mapRow(rs));
            }
            return sales;
        } catch (SQLException e) {
            throw new StorageException("Failed to load sales history from MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public List<Sale> findPage(int pageNumber, int pageSize) {
        int safePage = Math.max(1, pageNumber);
        int safeSize = Math.max(1, pageSize);
        int offset = (safePage - 1) * safeSize;

        List<Sale> page = new ArrayList<>();
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_FIND_PAGE)) {
            ps.setInt(1, safeSize);
            ps.setInt(2, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    page.add(mapRow(rs));
                }
            }
            return page;
        } catch (SQLException e) {
            throw new StorageException("Failed to load sales page from MySQL: " + e.getMessage(), e);
        }
    }

    @Override
    public Optional<Sale> findById(String id) {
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
            throw new StorageException("Failed to fetch sale '" + id + "': " + e.getMessage(), e);
        }
    }

    @Override
    public boolean existsById(String saleId) {
        if (saleId == null || saleId.trim().isEmpty()) {
            return false;
        }
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_EXISTS_BY_ID)) {
            ps.setString(1, saleId.trim().toUpperCase());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new StorageException("Failed to check sale existence: " + e.getMessage(), e);
        }
    }

    @Override
    public int countAll() {
        try (Connection conn = dbConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_COUNT_ALL);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt("total_count") : 0;
        } catch (SQLException e) {
            throw new StorageException("Failed to count sales in MySQL: " + e.getMessage(), e);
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
                    String id = rs.getString("sale_id");
                    if (id != null && id.toUpperCase().startsWith(upperPrefix)) {
                        try {
                            int num = Integer.parseInt(id.substring(upperPrefix.length()));
                            max = Math.max(max, num);
                        } catch (NumberFormatException ignored) {
                            // Ignore custom non-numeric sale IDs
                        }
                    }
                }
            }
            return max;
        } catch (SQLException e) {
            throw new StorageException("Failed to compute next sale ID sequence: " + e.getMessage(), e);
        }
    }

    @Override
    public void saveAll(List<Sale> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        try (Connection conn = dbConnection.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(SQL_UPSERT_SALE)) {
                for (Sale s : items) {
                    ps.setString(1, s.getSaleId());
                    ps.setString(2, s.getProductId().trim().toUpperCase());
                    ps.setInt(3, s.getQuantitySold());
                    ps.setDate(4, Date.valueOf(s.getSaleDate()));
                    ps.addBatch();
                }
                ps.executeBatch();
                conn.commit();
            } catch (SQLException e) {
                rollbackQuietly(conn, e);
                throw new StorageException("Failed to save sales batch to MySQL: " + e.getMessage(), e);
            } finally {
                restoreAutoCommit(conn);
            }
        } catch (SQLException e) {
            throw new StorageException("Database error while saving sales: " + e.getMessage(), e);
        }
    }

    private Sale mapRow(ResultSet rs) throws SQLException {
        return new Sale(
                rs.getString("sale_id"),
                rs.getString("product_id"),
                rs.getInt("quantity_sold"),
                rs.getDate("sale_date").toLocalDate()
        );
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
            // Connection is closing via try-with-resources
        }
    }
}

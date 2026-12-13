package com.smartinventory.repository;

import com.smartinventory.exception.StorageException;
import com.smartinventory.exception.ValidationException;
import com.smartinventory.model.Product;
import com.smartinventory.util.CsvUtils;
import com.smartinventory.util.ValidationUtils;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * CSV file persistence repository for Product records using UTF-8 character streams.
 * Uses temporary-file writes before replacing the target file to reduce corruption risk.
 */
public class ProductFileRepository implements Repository<Product, String> {

    public static final String CSV_HEADER =
            "productId,name,category,currentStock,minStock,unitPrice,supplierName";

    private final Path filePath;

    public ProductFileRepository(Path filePath) {
        this.filePath = filePath;
    }

    public Path getFilePath() {
        return filePath;
    }

    @Override
    public List<Product> findAll() {
        return loadFromPath(filePath).getRecords();
    }

    @Override
    public Optional<Product> findById(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return findAll().stream()
                .filter(p -> p.getProductId().equalsIgnoreCase(id.trim()))
                .findFirst();
    }

    /**
     * Loads products from any CSV path, collecting valid rows and detailed errors for malformed rows.
     */
    public CsvLoadResult<Product> loadFromPath(Path path) {
        List<Product> products = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        if (!Files.exists(path)) {
            return new CsvLoadResult<>(products, errors);
        }

        Set<String> seenIds = new HashSet<>();
        try (BufferedReader reader = new BufferedReader(
                new FileReader(path.toFile(), StandardCharsets.UTF_8))) {
            String line;
            int lineNumber = 0;

            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                // Skip header line if present on first non-empty line
                if (lineNumber == 1 && trimmed.toLowerCase().startsWith("productid,")) {
                    continue;
                }

                try {
                    List<String> cols = CsvUtils.parseLine(line);
                    if (cols.size() != 7) {
                        errors.add("Line " + lineNumber + ": Expected 7 columns but found " + cols.size() + ".");
                        continue;
                    }

                    String productId = ValidationUtils.requireNonBlank(cols.get(0), "Product ID");
                    ValidationUtils.requireValidIdFormat(productId, "Product ID");
                    String name = ValidationUtils.requireNonBlank(cols.get(1), "Product Name");
                    String category = ValidationUtils.requireNonBlank(cols.get(2), "Category");
                    int currentStock = ValidationUtils.requireNonNegativeInt(
                            ValidationUtils.parseIntStrict(cols.get(3), "Current Stock"), "Current Stock");
                    int minStock = ValidationUtils.requireNonNegativeInt(
                            ValidationUtils.parseIntStrict(cols.get(4), "Minimum Stock"), "Minimum Stock");
                    BigDecimal unitPrice = ValidationUtils.requireNonNegativePrice(
                            ValidationUtils.parseBigDecimalStrict(cols.get(5), "Unit Price"), "Unit Price");
                    String supplierName = ValidationUtils.requireNonBlank(cols.get(6), "Supplier Name");

                    String normalizedId = productId.toUpperCase();
                    if (!seenIds.add(normalizedId)) {
                        errors.add("Line " + lineNumber + ": Duplicate product ID '" + productId + "' skipped.");
                        continue;
                    }

                    products.add(new Product(productId, name, category, currentStock, minStock, unitPrice, supplierName));
                } catch (ValidationException | IllegalArgumentException ex) {
                    errors.add("Line " + lineNumber + ": " + ex.getMessage());
                }
            }
        } catch (IOException e) {
            throw new StorageException("Failed to read products file: " + path, e);
        }

        return new CsvLoadResult<>(products, errors);
    }

    @Override
    public void saveAll(List<Product> products) {
        try {
            if (filePath.getParent() != null) {
                Files.createDirectories(filePath.getParent());
            }

            Path tempPath = filePath.resolveSibling(filePath.getFileName().toString() + ".tmp");

            try (BufferedWriter writer = new BufferedWriter(
                    new FileWriter(tempPath.toFile(), StandardCharsets.UTF_8))) {
                writer.write(CSV_HEADER);
                writer.newLine();
                for (Product p : products) {
                    String row = CsvUtils.toCsvLine(
                            p.getProductId(),
                            p.getName(),
                            p.getCategory(),
                            String.valueOf(p.getCurrentStock()),
                            String.valueOf(p.getMinStock()),
                            p.getUnitPrice().toPlainString(),
                            p.getSupplierName()
                    );
                    writer.write(row);
                    writer.newLine();
                }
                writer.flush();
            }

            replaceFileSafely(tempPath, filePath);
        } catch (IOException e) {
            throw new StorageException("Failed to save products to file: " + filePath, e);
        }
    }

    private void replaceFileSafely(Path tempPath, Path targetPath) throws IOException {
        try {
            Files.move(tempPath, targetPath,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tempPath, targetPath, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}

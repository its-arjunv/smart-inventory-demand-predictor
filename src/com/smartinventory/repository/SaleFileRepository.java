package com.smartinventory.repository;

import com.smartinventory.exception.StorageException;
import com.smartinventory.exception.ValidationException;
import com.smartinventory.model.Sale;
import com.smartinventory.util.CsvUtils;
import com.smartinventory.util.ValidationUtils;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * CSV file persistence repository for Sale records using UTF-8 character streams.
 * Uses temporary-file writes before replacing the target file to reduce corruption risk.
 */
public class SaleFileRepository implements Repository<Sale, String> {

    public static final String CSV_HEADER = "saleId,productId,quantitySold,saleDate";

    private final Path filePath;

    public SaleFileRepository(Path filePath) {
        this.filePath = filePath;
    }

    public Path getFilePath() {
        return filePath;
    }

    @Override
    public List<Sale> findAll() {
        return loadFromPath(filePath).getRecords();
    }

    @Override
    public Optional<Sale> findById(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return findAll().stream()
                .filter(s -> s.getSaleId().equalsIgnoreCase(id.trim()))
                .findFirst();
    }

    /**
     * Loads sales from any CSV path, collecting valid rows and detailed errors for malformed rows.
     */
    public CsvLoadResult<Sale> loadFromPath(Path path) {
        List<Sale> sales = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        if (!Files.exists(path)) {
            return new CsvLoadResult<>(sales, errors);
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
                if (lineNumber == 1 && trimmed.toLowerCase().startsWith("saleid,")) {
                    continue;
                }

                try {
                    List<String> cols = CsvUtils.parseLine(line);
                    if (cols.size() != 4) {
                        errors.add("Line " + lineNumber + ": Expected 4 columns but found " + cols.size() + ".");
                        continue;
                    }

                    String saleId = ValidationUtils.requireNonBlank(cols.get(0), "Sale ID");
                    ValidationUtils.requireValidIdFormat(saleId, "Sale ID");
                    String productId = ValidationUtils.requireNonBlank(cols.get(1), "Product ID");
                    int quantitySold = ValidationUtils.requirePositiveInt(
                            ValidationUtils.parseIntStrict(cols.get(2), "Quantity Sold"), "Quantity Sold");
                    LocalDate saleDate = ValidationUtils.parseDateStrict(cols.get(3), "Sale Date");

                    String normalizedId = saleId.toUpperCase();
                    if (!seenIds.add(normalizedId)) {
                        errors.add("Line " + lineNumber + ": Duplicate sale ID '" + saleId + "' skipped.");
                        continue;
                    }

                    sales.add(new Sale(saleId, productId, quantitySold, saleDate));
                } catch (ValidationException | IllegalArgumentException ex) {
                    errors.add("Line " + lineNumber + ": " + ex.getMessage());
                }
            }
        } catch (IOException e) {
            throw new StorageException("Failed to read sales file: " + path, e);
        }

        return new CsvLoadResult<>(sales, errors);
    }

    @Override
    public void saveAll(List<Sale> sales) {
        try {
            if (filePath.getParent() != null) {
                Files.createDirectories(filePath.getParent());
            }

            Path tempPath = filePath.resolveSibling(filePath.getFileName().toString() + ".tmp");

            try (BufferedWriter writer = new BufferedWriter(
                    new FileWriter(tempPath.toFile(), StandardCharsets.UTF_8))) {
                writer.write(CSV_HEADER);
                writer.newLine();
                for (Sale s : sales) {
                    String row = CsvUtils.toCsvLine(
                            s.getSaleId(),
                            s.getProductId(),
                            String.valueOf(s.getQuantitySold()),
                            s.getSaleDate().toString()
                    );
                    writer.write(row);
                    writer.newLine();
                }
                writer.flush();
            }

            replaceFileSafely(tempPath, filePath);
        } catch (IOException e) {
            throw new StorageException("Failed to save sales to file: " + filePath, e);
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

package com.smartinventory;

import com.smartinventory.database.DatabaseConfig;
import com.smartinventory.database.DatabaseConnection;
import com.smartinventory.repository.JdbcProductRepository;
import com.smartinventory.repository.JdbcSaleRepository;
import com.smartinventory.repository.ProductRepository;
import com.smartinventory.repository.SaleRepository;
import com.smartinventory.service.DemandAnalysisService;
import com.smartinventory.service.InventoryService;
import com.smartinventory.ui.ConsoleApp;

/**
 * Application entry point for Smart Inventory Demand Predictor (CA-4: JDBC + MySQL 8).
 * Remains 100% terminal-based using ConsoleApp.
 */
public class Main {
    public static void main(String[] args) {
        DatabaseConfig dbConfig = DatabaseConfig.loadDefault();
        DatabaseConnection dbConnection = new DatabaseConnection(dbConfig);

        ProductRepository productRepository = new JdbcProductRepository(dbConnection);
        SaleRepository saleRepository = new JdbcSaleRepository(dbConnection);

        InventoryService inventoryService = new InventoryService(
                productRepository, saleRepository, dbConnection);
        DemandAnalysisService demandService = new DemandAnalysisService();

        ConsoleApp app = new ConsoleApp(inventoryService, demandService);
        app.run();
    }
}

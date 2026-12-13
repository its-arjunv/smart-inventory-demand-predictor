package com.smartinventory.extension;

import com.smartinventory.model.DemandReport;

import java.util.LinkedList;
import java.util.List;
import java.util.Queue;

/**
 * OPTIONAL EXTENSION (CA-3 Syllabus: Inter-Thread Communication).
 *
 * Demonstrates Producer-Consumer coordination using a bounded monitor buffer,
 * guarded while-loops, wait(), and notifyAll().
 *
 * Core inventory operations do NOT depend on this class. It can be invoked
 * optionally from Menu Option 15 to show how low-stock alerts could be processed
 * asynchronously by a background alert consumer.
 */
public class StockAlertDemo {

    /**
     * Bounded thread-safe buffer coordinated with wait() and notifyAll().
     */
    static class AlertBuffer {
        private final Queue<String> queue = new LinkedList<>();
        private final int capacity;
        private boolean producerFinished = false;

        AlertBuffer(int capacity) {
            this.capacity = capacity;
        }

        public synchronized void put(String alertMessage) throws InterruptedException {
            // Guarded block: always check condition inside a while loop
            while (queue.size() >= capacity) {
                wait();
            }
            queue.add(alertMessage);
            notifyAll();
        }

        public synchronized void markFinished() {
            producerFinished = true;
            notifyAll();
        }

        public synchronized String take() throws InterruptedException {
            // Wait while empty and producer is still active
            while (queue.isEmpty() && !producerFinished) {
                wait();
            }
            if (queue.isEmpty()) {
                return null; // Signals consumer to stop cleanly
            }
            String msg = queue.poll();
            notifyAll();
            return msg;
        }
    }

    /**
     * Runs a short, deterministic Producer-Consumer demonstration for all products
     * currently needing reorder.
     */
    public void runDemo(List<DemandReport> reorderSuggestions) {
        System.out.println("\n--- Optional Extension: Producer-Consumer Stock Alert Demo ---");
        if (reorderSuggestions.isEmpty()) {
            System.out.println("No products currently require restocking. Nothing to enqueue.");
            return;
        }

        AlertBuffer buffer = new AlertBuffer(2); // Small capacity (2) ensures wait()/notifyAll() coordination

        Thread producer = new Thread(() -> {
            try {
                for (DemandReport report : reorderSuggestions) {
                    String alert = String.format("[%s] %s (%s) -> Current: %d, Suggested Order: %d (%s)",
                            report.getUrgencyLevel().getLabel(),
                            report.getProduct().getProductId(),
                            report.getProduct().getName(),
                            report.getProduct().getCurrentStock(),
                            report.getSuggestedReorderQuantity(),
                            report.getReason());
                    buffer.put(alert);
                    System.out.println("  [Producer] Enqueued alert for " + report.getProduct().getProductId());
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                buffer.markFinished();
            }
        }, "Alert-Producer");

        Thread consumer = new Thread(() -> {
            try {
                String alert;
                while ((alert = buffer.take()) != null) {
                    System.out.println("  [Consumer] Dispatched -> " + alert);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "Alert-Consumer");

        producer.start();
        consumer.start();

        try {
            producer.join();
            consumer.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.out.println("Alert demo was interrupted.");
        }
        System.out.println("--- Producer-Consumer Demo Completed ---");
    }
}

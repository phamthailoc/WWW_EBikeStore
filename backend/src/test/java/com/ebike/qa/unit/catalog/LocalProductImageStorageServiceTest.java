package com.ebike.qa.unit.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ebike.config.LocalStorageProperties;
import com.ebike.service.product.ProductImageStorageService;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class LocalProductImageStorageServiceTest {
    @TempDir Path directory;
    private ProductImageStorageService service;

    @BeforeEach
    void setUp() {
        LocalStorageProperties properties = new LocalStorageProperties();
        properties.setDirectory(directory.toString());
        service = new ProductImageStorageService(properties);
    }

    @Test
    void storesBytesAndDeletesOnlyTheRequestedImage() throws Exception {
        assertThat(service.upload("products/5/front.png", new byte[] {1, 2}, "image/png"))
            .isEqualTo("/uploads/products/5/front.png");
        assertThat(Files.readAllBytes(directory.resolve("products/5/front.png"))).containsExactly(1, 2);
        service.delete("products/5/front.png");
        assertThat(directory.resolve("products/5/front.png")).doesNotExist();
        service.delete("products/5/front.png");
    }

    @Test
    void refusesPathsOutsideTheProductDirectory() {
        for (String key : new String[] {"../outside.png", "products/../../outside.png", "C:/outside.png", "products/../private.txt", "products\\outside.png"}) {
            assertThatThrownBy(() -> service.upload(key, new byte[] {1}, "image/png"))
                .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> service.delete(key)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void rollbackRemovesTheNewFileAndKeepsThePreviousFile() {
        service.upload("products/old.png", new byte[] {1}, "image/png");
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.upload("products/new.png", new byte[] {2}, "image/png");
            service.deleteAfterCommit("products/old.png");
            assertThat(directory.resolve("products/old.png")).exists();
            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }
            assertThat(directory.resolve("products/new.png")).doesNotExist();
            assertThat(directory.resolve("products/old.png")).exists();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void commitRemovesOldFileAndRetainsNewFile() {
        service.upload("products/old.png", new byte[] {1}, "image/png");
        TransactionSynchronizationManager.initSynchronization();
        try {
            service.upload("products/new.png", new byte[] {2}, "image/png");
            service.deleteAfterCommit("products/old.png");
            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCommit();
                synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            }
            assertThat(directory.resolve("products/old.png")).doesNotExist();
            assertThat(directory.resolve("products/new.png")).exists();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}

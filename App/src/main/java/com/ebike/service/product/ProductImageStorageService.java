package com.ebike.service.product;

import com.ebike.config.LocalStorageProperties;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProductImageStorageService {
    private static final Logger LOGGER = LoggerFactory.getLogger(ProductImageStorageService.class);
    private final Path root;

    public ProductImageStorageService(LocalStorageProperties properties) {
        root = Path.of(properties.getDirectory()).toAbsolutePath().normalize();
    }

    public String upload(String key, byte[] content, String contentType) {
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content, StandardOpenOption.CREATE_NEW);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Không thể lưu ảnh vào thư mục upload.", exception);
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        deleteQuietly(key);
                    }
                }
            });
        }
        return "/uploads/" + key;
    }

    public void delete(String key) {
        Path target = resolve(key);
        try {
            Files.deleteIfExists(target);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Không thể xóa file ảnh local.", exception);
        }
    }

    public void deleteAfterCommit(String key) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    deleteQuietly(key);
                }
            });
        } else {
            deleteQuietly(key);
        }
    }

    public String getProductImagePrefix() {
        return "products";
    }

    private Path resolve(String key) {
        if (key == null || key.isBlank() || key.contains("\\") || !key.startsWith("products/")) {
            throw new IllegalArgumentException("Đường dẫn ảnh local không hợp lệ.");
        }
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root.resolve("products")) || target.equals(root.resolve("products"))) {
            throw new IllegalArgumentException("Đường dẫn ảnh nằm ngoài thư mục sản phẩm.");
        }
        return target;
    }

    private void deleteQuietly(String key) {
        try {
            delete(key);
        } catch (RuntimeException exception) {
            LOGGER.warn("Không thể dọn file ảnh local {}", key, exception);
        }
    }
}

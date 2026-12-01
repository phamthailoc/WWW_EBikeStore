package com.ebike.service.product;

import com.ebike.config.CacheNames;
import com.ebike.dto.product.response.AdminProductImageDto;
import com.ebike.model.entity.product.Product;
import com.ebike.model.entity.product.ProductImage;
import com.ebike.model.entity.product.ProductImageStatus;
import com.ebike.model.entity.product.ProductVariant;
import com.ebike.model.entity.product.StorageProvider;
import com.ebike.repository.product.ProductImageRepository;
import com.ebike.repository.product.ProductRepository;
import com.ebike.repository.product.ProductVariantRepository;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class AdminProductImageService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AdminProductImageService.class);

    private static final Set<String> ALLOWED_IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");
    /** Longest original file name kept in a local storage key. */
    private static final int MAX_FILENAME_LENGTH = 100;

    private final ProductRepository productRepository;
    private final ProductVariantRepository productVariantRepository;
    private final ProductImageRepository productImageRepository;
    private final ProductImageStorageService storageService;

    public AdminProductImageService(
        ProductRepository productRepository,
        ProductVariantRepository productVariantRepository,
        ProductImageRepository productImageRepository,
        ProductImageStorageService storageService
    ) {
        this.productRepository = productRepository;
        this.productVariantRepository = productVariantRepository;
        this.productImageRepository = productImageRepository;
        this.storageService = storageService;
    }

    @Caching(evict = {
        @CacheEvict(cacheNames = CacheNames.PRODUCT_LIST_CACHE, allEntries = true),
        @CacheEvict(cacheNames = CacheNames.PRODUCT_DETAIL_CACHE, allEntries = true)
    })
    public AdminProductImageDto uploadImage(
        Long productId,
        Long variantId,
        MultipartFile file,
        String altText,
        Integer sortOrder,
        Boolean primaryImage
    ) {
        Product product = findProduct(productId);
        ProductVariant variant = validateVariant(product, variantId);
        byte[] content = readImageBytes(file);
        String contentType = resolveContentType(file, content);
        String storageKey = buildStorageKey(product.getId(), variant == null ? null : variant.getId(), file.getOriginalFilename(), contentType);
        String publicUrl = storageService.upload(storageKey, content, contentType);

        ProductImage image = new ProductImage();
        image.setProduct(product);
        image.setVariant(variant);
        image.setImageUrl(publicUrl);
        image.setAltText(normalizeText(altText));
        image.setSortOrder(sortOrder == null ? 0 : sortOrder);
        image.setPrimaryImage(Boolean.TRUE.equals(primaryImage));
        image.setStorageProvider(StorageProvider.LOCAL);
        image.setStorageBucket(null);
        image.setStorageRegion(null);
        // Keep the existing key column for compatibility with the database and API.
        image.setS3Key(storageKey);
        image.setMimeType(contentType);
        image.setFileSize(file.getSize());
        image.setChecksumSha256(sha256Hex(content));
        image.setStatus(ProductImageStatus.ACTIVE);

        if (Boolean.TRUE.equals(primaryImage)) {
            clearPrimaryImage(product, variant, null);
        }

        try {
            ProductImage saved = productImageRepository.save(image);
            return toDto(saved);
        } catch (RuntimeException exception) {
            tryDeleteStorageObject(storageKey);
            throw exception;
        }
    }

    @Caching(evict = {
        @CacheEvict(cacheNames = CacheNames.PRODUCT_LIST_CACHE, allEntries = true),
        @CacheEvict(cacheNames = CacheNames.PRODUCT_DETAIL_CACHE, allEntries = true)
    })
    public AdminProductImageDto updateImage(
        Long imageId,
        MultipartFile file,
        String altText,
        Integer sortOrder,
        Boolean primaryImage
    ) {
        ProductImage image = findImage(imageId);
        String previousKey = image.getS3Key();
        StorageProvider previousProvider = image.getStorageProvider();
        String uploadedReplacementKey = null;

        if (file != null && !file.isEmpty()) {
            byte[] content = readImageBytes(file);
            String contentType = resolveContentType(file, content);
            String newKey = buildStorageKey(
                image.getProduct().getId(),
                image.getVariant() == null ? null : image.getVariant().getId(),
                file.getOriginalFilename(), contentType
            );
            String publicUrl = storageService.upload(newKey, content, contentType);

            try {
                image.setImageUrl(publicUrl);
                image.setStorageProvider(StorageProvider.LOCAL);
                image.setStorageBucket(null);
                image.setStorageRegion(null);
                image.setS3Key(newKey);
                image.setMimeType(contentType);
                image.setFileSize(file.getSize());
                image.setChecksumSha256(sha256Hex(content));
                uploadedReplacementKey = newKey;
            } catch (RuntimeException exception) {
                tryDeleteStorageObject(newKey);
                throw exception;
            }
        }

        if (altText != null) {
            image.setAltText(normalizeText(altText));
        }
        if (sortOrder != null) {
            image.setSortOrder(sortOrder);
        }
        if (primaryImage != null) {
            image.setPrimaryImage(primaryImage);
            if (Boolean.TRUE.equals(primaryImage)) {
                clearPrimaryImage(image.getProduct(), image.getVariant(), image.getId());
            }
        }

        ProductImage saved;
        try {
            saved = productImageRepository.save(image);
        } catch (RuntimeException exception) {
            if (uploadedReplacementKey != null) {
                tryDeleteStorageObject(uploadedReplacementKey);
            }
            throw exception;
        }

        if (file != null && !file.isEmpty() && previousProvider == StorageProvider.LOCAL && previousKey != null
            && !Objects.equals(previousKey, image.getS3Key())) {
            storageService.deleteAfterCommit(previousKey);
        }

        return toDto(saved);
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    @Caching(evict = {
        @CacheEvict(cacheNames = CacheNames.PRODUCT_LIST_CACHE, allEntries = true),
        @CacheEvict(cacheNames = CacheNames.PRODUCT_DETAIL_CACHE, allEntries = true)
    })
    public void deleteImage(Long imageId) {
        ProductImage image = findImage(imageId);
        image.setStatus(ProductImageStatus.PENDING_DELETE);
        image.setDeletedAt(LocalDateTime.now());
        image.setPrimaryImage(false);
        productImageRepository.save(image);

        image.setStatus(ProductImageStatus.DELETED);
        productImageRepository.save(image);
        if (image.getStorageProvider() == StorageProvider.LOCAL && image.getS3Key() != null && !image.getS3Key().isBlank()) {
            storageService.deleteAfterCommit(image.getS3Key());
        }

        ensurePrimaryImageExists(image.getProduct(), image.getVariant());
    }

    public AdminProductImageDto getImage(Long imageId) {
        return toDto(findImage(imageId));
    }

    public List<AdminProductImageDto> listImagesByProduct(Long productId) {
        findProduct(productId);
        return productImageRepository.findByProductIdOrderBySortOrderAsc(productId).stream()
            .filter(image -> image.getStatus() == null || image.getStatus() == ProductImageStatus.ACTIVE)
            .sorted(Comparator.comparing(ProductImage::getSortOrder).thenComparing(ProductImage::getId))
            .map(this::toDto)
            .toList();
    }

    private Product findProduct(Long productId) {
        return productRepository.findById(productId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy sản phẩm."));
    }

    private ProductVariant validateVariant(Product product, Long variantId) {
        if (variantId == null) {
            return null;
        }

        ProductVariant variant = productVariantRepository.findById(variantId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy màu xe."));

        if (!Objects.equals(variant.getProduct().getId(), product.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Màu xe này không thuộc sản phẩm đã chọn.");
        }

        return variant;
    }

    private ProductImage findImage(Long imageId) {
        ProductImage image = productImageRepository.findById(imageId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ảnh."));

        if (image.getStatus() == ProductImageStatus.DELETED) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy ảnh.");
        }
        return image;
    }

    private byte[] readImageBytes(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng chọn tệp ảnh.");
        }

        try {
            return file.getBytes();
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không đọc được tệp ảnh.", exception);
        }
    }

    /** The declared type must be JPEG, PNG, WebP or GIF (SVG can carry scripts) and the first bytes must really be that image format. */
    private String resolveContentType(MultipartFile file, byte[] content) {
        String contentType = file.getContentType();
        String declared = contentType == null ? "" : contentType.trim().toLowerCase(Locale.ROOT);
        if (declared.equals("image/jpg")) {
            declared = "image/jpeg";
        }
        if (!ALLOWED_IMAGE_TYPES.contains(declared)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chỉ tải lên được ảnh JPEG, PNG, WebP hoặc GIF.");
        }
        if (!declared.equals(detectImageType(content))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nội dung tệp không phải ảnh " + declared.substring("image/".length()).toUpperCase(Locale.ROOT) + " hợp lệ.");
        }
        // Only the non-standard alias is normalised; every other declared type is stored as given.
        return contentType.trim().equalsIgnoreCase("image/jpg") ? "image/jpeg" : contentType.trim();
    }

    /** The image format the first bytes show (magic numbers), or null when they are none of the allowed formats. */
    static String detectImageType(byte[] b) {
        if (b == null) {
            return null;
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
            && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return "image/png";
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
            && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        if (b.length >= 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8' && (b[4] == '7' || b[4] == '9') && b[5] == 'a') {
            return "image/gif";
        }
        return null;
    }

    private String buildStorageKey(Long productId, Long variantId, String originalFilename, String contentType) {
        String sanitizedFilename = sanitizeFilename(originalFilename);
        String extension = switch (contentType.toLowerCase(Locale.ROOT)) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            case "image/gif" -> ".gif";
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Định dạng ảnh không hợp lệ.");
        };
        int dot = sanitizedFilename.lastIndexOf('.');
        sanitizedFilename = (dot > 0 ? sanitizedFilename.substring(0, dot) : sanitizedFilename) + extension;
        String scope = variantId == null ? "gallery" : "variants/" + variantId;
        return storageService.getProductImagePrefix().replaceAll("^/+|/+$", "")
            + "/" + productId
            + "/" + scope
            + "/" + UUID.randomUUID()
            + "-" + sanitizedFilename;
    }

    private String sanitizeFilename(String originalFilename) {
        String filename = originalFilename == null || originalFilename.isBlank() ? "image.bin" : originalFilename.trim();
        String safe = filename.replaceAll("[^a-zA-Z0-9._-]", "-");
        if (safe.length() > MAX_FILENAME_LENGTH) {
            int dot = safe.lastIndexOf('.');
            String extension = dot >= 0 && safe.length() - dot <= 10 ? safe.substring(dot) : "";
            safe = safe.substring(0, MAX_FILENAME_LENGTH - extension.length()) + extension;
        }
        return safe;
    }

    private String normalizeText(String value) {
        return value == null ? null : value.trim();
    }

    private String sha256Hex(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private void clearPrimaryImage(Product product, ProductVariant variant, Long excludedImageId) {
        for (ProductImage item : product.getImages()) {
            if (item.getStatus() != null && item.getStatus() != ProductImageStatus.ACTIVE) {
                continue;
            }
            boolean sameScope = variant == null
                ? item.getVariant() == null
                : item.getVariant() != null && Objects.equals(item.getVariant().getId(), variant.getId());
            if (!sameScope) {
                continue;
            }
            if (excludedImageId != null && Objects.equals(item.getId(), excludedImageId)) {
                continue;
            }
            item.setPrimaryImage(false);
        }
    }

    private void ensurePrimaryImageExists(Product product, ProductVariant variant) {
        List<ProductImage> scopedImages = product.getImages().stream()
            .filter(item -> item.getStatus() == null || item.getStatus() == ProductImageStatus.ACTIVE)
            .filter(item -> variant == null
                ? item.getVariant() == null
                : item.getVariant() != null && Objects.equals(item.getVariant().getId(), variant.getId()))
            .sorted(Comparator.comparing(ProductImage::getSortOrder).thenComparing(ProductImage::getId))
            .toList();

        if (scopedImages.isEmpty() || scopedImages.stream().anyMatch(ProductImage::getPrimaryImage)) {
            return;
        }

        ProductImage firstImage = scopedImages.get(0);
        firstImage.setPrimaryImage(true);
        productImageRepository.save(firstImage);
    }

    private void tryDeleteStorageObject(String storageKey) {
        try {
            storageService.delete(storageKey);
        } catch (RuntimeException exception) {
            LOGGER.warn("Failed to delete local image for key {}", storageKey, exception);
        }
    }

    private AdminProductImageDto toDto(ProductImage image) {
        return new AdminProductImageDto(
            image.getId(),
            image.getProduct().getId(),
            image.getVariant() == null ? null : image.getVariant().getId(),
            image.getImageUrl(),
            image.getAltText(),
            image.getSortOrder(),
            image.getPrimaryImage(),
            image.getStorageProvider(),
            image.getStorageBucket(),
            image.getStorageRegion(),
            image.getS3Key(),
            image.getMimeType(),
            image.getFileSize(),
            image.getChecksumSha256(),
            image.getStatus(),
            image.getDeletedAt(),
            image.getCreatedAt(),
            image.getUpdatedAt()
        );
    }
}

package com.ebike.service.product;

import com.ebike.dto.product.response.CategorySummaryDto;
import com.ebike.dto.product.response.ProductDetailDto;
import com.ebike.dto.product.response.ProductFilterOptionsDto;
import com.ebike.dto.product.response.ProductSpecificationDto;
import com.ebike.dto.product.response.ProductSummaryDto;
import com.ebike.dto.product.response.ProductVariantDto;
import com.ebike.model.entity.product.Product;
import com.ebike.model.entity.product.ProductImage;
import com.ebike.model.entity.product.ProductImageStatus;
import com.ebike.model.entity.product.ProductSpecification;
import com.ebike.model.entity.product.ProductVariant;
import com.ebike.model.entity.product.BatteryType;
import com.ebike.model.entity.product.VehicleType;
import com.ebike.repository.product.ProductRepository;
import com.ebike.config.CacheNames;
import java.math.BigDecimal;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import com.ebike.util.SearchTextFolder;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class ProductService {

    private static final int DEFAULT_RELATED_PRODUCT_LIMIT = 4;
    private static final int MAX_RELATED_PRODUCT_LIMIT = 12;

    /** Escape character of the search LIKE (not a backslash: MariaDB also treats a backslash in a string literal as an escape). */
    private static final char LIKE_ESCAPE = '!';
    private static final int MAX_SEARCH_TERMS = 8;
    /** Vietnamese alphabet order for the name sort (A, Á, B ... D, Đ, E). */
    private static final Collator VIETNAMESE_COLLATOR = Collator.getInstance(new Locale("vi", "VN"));

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Cacheable(cacheNames = CacheNames.PRODUCT_LIST_CACHE)
    public List<ProductSummaryDto> getProducts(
        String query,
        Integer categoryId,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        String brand,
        String vehicleType,
        String batteryType,
        BigDecimal minRangeKm,
        BigDecimal maxRangeKm,
        Boolean inStock,
        String sortBy,
        String sortDir
    ) {
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Giá tối thiểu không được lớn hơn giá tối đa.");
        }
        if (minRangeKm != null && maxRangeKm != null && minRangeKm.compareTo(maxRangeKm) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quãng đường tối thiểu không được lớn hơn quãng đường tối đa.");
        }
        Specification<Product> specification = Specification.where(isActive());

        if (query != null && !query.trim().isEmpty()) {
            specification = specification.and(nameOrDescriptionContains(query.trim()));
        }
        if (categoryId != null) {
            specification = specification.and(hasCategoryId(categoryId));
        }
        if (minPrice != null) {
            specification = specification.and(hasMinPrice(minPrice));
        }
        if (maxPrice != null) {
            specification = specification.and(hasMaxPrice(maxPrice));
        }
        if (brand != null && !brand.trim().isEmpty()) {
            specification = specification.and(hasBrand(brand.trim()));
        }
        if (vehicleType != null && !vehicleType.trim().isEmpty()) {
            specification = specification.and(hasVehicleType(vehicleType.trim()));
        }
        if (batteryType != null && !batteryType.trim().isEmpty()) {
            specification = specification.and(hasBatteryType(batteryType.trim()));
        }
        if (minRangeKm != null) {
            specification = specification.and(hasMinRangeKm(minRangeKm));
        }
        if (maxRangeKm != null) {
            specification = specification.and(hasMaxRangeKm(maxRangeKm));
        }
        if (Boolean.TRUE.equals(inStock)) {
            specification = specification.and(hasStockAvailable());
        }

        List<Product> products = new ArrayList<>(productRepository.findAll(specification));
        Comparator<Product> comparator = resolveSortComparator(sortBy, sortDir);
        if (comparator != null) {
            products.sort(comparator);
        }

        return products.stream()
            .map(this::toSummaryDto)
            .toList();
    }

    public ProductFilterOptionsDto getFilterOptions() {
        List<Product> products = productRepository.findAll(isActive());
        TreeSet<String> brands = new TreeSet<>();
        TreeSet<String> vehicleTypes = new TreeSet<>();
        TreeSet<String> batteryTypes = new TreeSet<>();

        for (Product product : products) {
            ProductSpecification specification = product.getSpecification();
            if (specification == null) {
                continue;
            }
            if (specification.getBrand() != null && !specification.getBrand().isBlank()) {
                brands.add(specification.getBrand().trim());
            }
            if (specification.getVehicleType() != null) {
                vehicleTypes.add(specification.getVehicleType().name());
            }
            if (specification.getBatteryType() != null) {
                batteryTypes.add(specification.getBatteryType().name());
            }
        }

        return new ProductFilterOptionsDto(
            new ArrayList<>(brands),
            new ArrayList<>(vehicleTypes),
            new ArrayList<>(batteryTypes)
        );
    }

    @Cacheable(cacheNames = CacheNames.PRODUCT_DETAIL_CACHE, key = "#slug")
    public ProductDetailDto getProductBySlug(String slug) {
        Product product = productRepository.findDetailBySlug(slug)
            .filter(item -> Boolean.TRUE.equals(item.getActive()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy sản phẩm."));

        return toDetailDto(product);
    }

    public List<ProductSummaryDto> getRelatedProducts(String slug, Integer limit) {
        Product product = productRepository.findBySlug(slug)
            .filter(item -> Boolean.TRUE.equals(item.getActive()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy sản phẩm."));

        int resolvedLimit = resolveRelatedProductLimit(limit);

        return productRepository.findAll(isActive()).stream()
            .filter(candidate -> !candidate.getId().equals(product.getId()))
            .map(candidate -> new RelatedProductCandidate(candidate, calculateRelatedScore(product, candidate)))
            .filter(candidate -> candidate.score() > 0)
            .sorted(
                Comparator.comparingInt(RelatedProductCandidate::score).reversed()
                    .thenComparing(candidate -> candidate.product().getRating(), Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(candidate -> candidate.product().getName())
            )
            .limit(resolvedLimit)
            .map(candidate -> toSummaryDto(candidate.product()))
            .toList();
    }

    private Specification<Product> isActive() {
        return (root, query, criteriaBuilder) -> criteriaBuilder.isTrue(root.get("active"));
    }

    private Specification<Product> hasCategoryId(Integer categoryId) {
        return (root, query, criteriaBuilder) -> criteriaBuilder.equal(root.get("category").get("id"), categoryId);
    }

    private Specification<Product> hasMinPrice(BigDecimal minPrice) {
        return (root, query, criteriaBuilder) -> criteriaBuilder.greaterThanOrEqualTo(effectivePriceExpression(root, criteriaBuilder), minPrice);
    }

    private Specification<Product> hasMaxPrice(BigDecimal maxPrice) {
        return (root, query, criteriaBuilder) -> criteriaBuilder.lessThanOrEqualTo(effectivePriceExpression(root, criteriaBuilder), maxPrice);
    }

    /** What the shopper pays: the discount price when there is one, else the list price (same as the cards and the price sort). */
    private Expression<BigDecimal> effectivePriceExpression(Root<Product> root, CriteriaBuilder criteriaBuilder) {
        return criteriaBuilder.coalesce(root.<BigDecimal>get("discountPrice"), root.<BigDecimal>get("price"));
    }

    private Specification<Product> nameOrDescriptionContains(String queryText) {
        return (root, query, criteriaBuilder) -> {
            // Every word must appear somewhere in name, description, category or brand (in any order), so "xe may" finds "Xe máy điện".
            List<Predicate> parts = new ArrayList<>();
            for (String term : SearchTextFolder.fold(queryText).trim().split("\s+")) {
                if (term.isEmpty() || parts.size() >= MAX_SEARCH_TERMS) {
                    continue;
                }
                String pattern = "%" + SearchTextFolder.escapeLike(term, LIKE_ESCAPE) + "%";
                parts.add(criteriaBuilder.like(root.<String>get("searchText"), pattern, LIKE_ESCAPE));
            }
            return parts.size() == 1 ? parts.get(0) : criteriaBuilder.and(parts.toArray(new Predicate[0]));
        };
    }

    private Specification<Product> hasBrand(String brand) {
        return (root, query, criteriaBuilder) -> {
            Join<Product, ProductSpecification> specification = root.join("specification", JoinType.INNER);
            return criteriaBuilder.like(
                criteriaBuilder.lower(specification.get("brand")),
                "%" + brand.toLowerCase(Locale.ROOT) + "%"
            );
        };
    }

    private Specification<Product> hasVehicleType(String vehicleType) {
        VehicleType parsedType = parseVehicleType(vehicleType);
        return (root, query, criteriaBuilder) -> {
            Join<Product, ProductSpecification> specification = root.join("specification", JoinType.INNER);
            return criteriaBuilder.equal(specification.get("vehicleType"), parsedType);
        };
    }

    private Specification<Product> hasBatteryType(String batteryType) {
        BatteryType parsedType = parseBatteryType(batteryType);
        return (root, query, criteriaBuilder) -> {
            Join<Product, ProductSpecification> specification = root.join("specification", JoinType.INNER);
            return criteriaBuilder.equal(specification.get("batteryType"), parsedType);
        };
    }

    private Specification<Product> hasMinRangeKm(BigDecimal minRangeKm) {
        return (root, query, criteriaBuilder) -> {
            Join<Product, ProductSpecification> specification = root.join("specification", JoinType.INNER);
            return criteriaBuilder.greaterThanOrEqualTo(specification.get("maxRangeKm"), minRangeKm);
        };
    }

    private Specification<Product> hasMaxRangeKm(BigDecimal maxRangeKm) {
        return (root, query, criteriaBuilder) -> {
            Join<Product, ProductSpecification> specification = root.join("specification", JoinType.INNER);
            return criteriaBuilder.lessThanOrEqualTo(specification.get("maxRangeKm"), maxRangeKm);
        };
    }

    private Specification<Product> hasStockAvailable() {
        return (root, query, criteriaBuilder) -> criteriaBuilder.greaterThan(root.get("stockQuantity"), 0);
    }

    private VehicleType parseVehicleType(String rawValue) {
        try {
            return VehicleType.valueOf(rawValue.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bộ lọc loại xe không hợp lệ.");
        }
    }

    private BatteryType parseBatteryType(String rawValue) {
        try {
            return BatteryType.valueOf(rawValue.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bộ lọc loại pin không hợp lệ.");
        }
    }

    private Comparator<Product> resolveSortComparator(String sortBy, String sortDir) {
        if (sortBy == null || sortBy.isBlank()) {
            return null;
        }

        boolean ascending = !"desc".equalsIgnoreCase(sortDir);
        return switch (sortBy.trim().toLowerCase(Locale.ROOT)) {
            case "price" -> ascending
                ? Comparator.comparing(this::effectivePrice)
                : Comparator.comparing(this::effectivePrice).reversed();
            case "name" -> {
                Comparator<Product> byName = Comparator.comparing(
                    (Product product) -> product.getName().toLowerCase(Locale.ROOT), VIETNAMESE_COLLATOR
                );
                yield ascending ? byName : byName.reversed();
            }
            case "newest" -> ascending
                ? Comparator.comparing(Product::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                : Comparator.comparing(Product::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()));
            default -> null;
        };
    }

    private BigDecimal effectivePrice(Product product) {
        return product.getDiscountPrice() == null ? product.getPrice() : product.getDiscountPrice();
    }

    private int resolveRelatedProductLimit(Integer limit) {
        if (limit == null || limit <= 0) {
            return DEFAULT_RELATED_PRODUCT_LIMIT;
        }
        return Math.min(limit, MAX_RELATED_PRODUCT_LIMIT);
    }

    private int calculateRelatedScore(Product product, Product candidate) {
        int score = 0;

        if (product.getCategory() != null && candidate.getCategory() != null
            && product.getCategory().getId().equals(candidate.getCategory().getId())) {
            score += 5;
        }

        ProductSpecification productSpecification = product.getSpecification();
        ProductSpecification candidateSpecification = candidate.getSpecification();
        if (productSpecification != null && candidateSpecification != null) {
            if (sameText(productSpecification.getBrand(), candidateSpecification.getBrand())) {
                score += 3;
            }
            if (productSpecification.getVehicleType() != null
                && productSpecification.getVehicleType() == candidateSpecification.getVehicleType()) {
                score += 3;
            }
        }

        if (isPriceNear(product.getDiscountPrice() == null ? product.getPrice() : product.getDiscountPrice(),
            candidate.getDiscountPrice() == null ? candidate.getPrice() : candidate.getDiscountPrice())) {
            score += 2;
        }

        return score;
    }

    private boolean sameText(String first, String second) {
        if (first == null || second == null) {
            return false;
        }
        return first.trim().toLowerCase(Locale.ROOT).equals(second.trim().toLowerCase(Locale.ROOT));
    }

    private boolean isPriceNear(BigDecimal productPrice, BigDecimal candidatePrice) {
        if (productPrice == null || candidatePrice == null || productPrice.signum() <= 0) {
            return false;
        }
        BigDecimal lowerBound = productPrice.multiply(new BigDecimal("0.70"));
        BigDecimal upperBound = productPrice.multiply(new BigDecimal("1.30"));
        return candidatePrice.compareTo(lowerBound) >= 0 && candidatePrice.compareTo(upperBound) <= 0;
    }

    private record RelatedProductCandidate(Product product, int score) {
    }

    public ProductSummaryDto toSummaryDto(Product product) {
        return new ProductSummaryDto(
            product.getId(),
            product.getName(),
            product.getSlug(),
            product.getDescription(),
            product.getPrice(),
            product.getDiscountPrice(),
            product.getRating(),
            product.getReviewCount(),
            product.getStockQuantity(),
            product.getFeatured(),
            new CategorySummaryDto(
                product.getCategory().getId(),
                product.getCategory().getName(),
                product.getCategory().getSlug()
            ),
            mapImages(product)
        );
    }

    private ProductDetailDto toDetailDto(Product product) {
        return new ProductDetailDto(
            product.getId(),
            product.getName(),
            product.getSlug(),
            product.getDescription(),
            product.getPrice(),
            product.getDiscountPrice(),
            product.getRating(),
            product.getReviewCount(),
            product.getStockQuantity(),
            product.getFeatured(),
            new CategorySummaryDto(
                product.getCategory().getId(),
                product.getCategory().getName(),
                product.getCategory().getSlug()
            ),
            mapSpecification(product.getSpecification()),
            product.getVariants().stream()
                .filter(variant -> Boolean.TRUE.equals(variant.getActive()))
                .filter(variant -> mapVariantImage(variant) != null)
                .sorted(Comparator.comparing((ProductVariant variant) -> !Boolean.TRUE.equals(variant.getDefaultVariant()))
                    .thenComparing(ProductVariant::getId))
                .map(this::mapVariant)
                .toList(),
            mapImages(product)
        );
    }

    private ProductSpecificationDto mapSpecification(ProductSpecification specification) {
        if (specification == null) {
            return null;
        }
        return new ProductSpecificationDto(
            specification.getModelCode(),
            specification.getBrand(),
            specification.getVehicleType() == null ? null : specification.getVehicleType().name(),
            specification.getBatteryType() == null ? null : specification.getBatteryType().name(),
            specification.getBatteryCapacityAh(),
            specification.getMaxSpeedKmh(),
            specification.getMaxRangeKm(),
            specification.getMotorPowerWatts(),
            specification.getBrakeType() == null ? null : specification.getBrakeType().name(),
            specification.getDriveType() == null ? null : specification.getDriveType().name(),
            specification.getWarrantyMonths(),
            VehicleRegistration.requiresRegistration(specification)
        );
    }

    private ProductVariantDto mapVariant(ProductVariant variant) {
        return new ProductVariantDto(
            variant.getId(),
            variant.getSku(),
            variant.getVariantName(),
            variant.getColorName(),
            variant.getColorHex(),
            mapVariantImage(variant),
            variant.getBatteryCapacityAh(),
            variant.getAdditionalPrice(),
            variant.getStockQuantity(),
            variant.getDefaultVariant(),
            variant.getImages().stream()
                .filter(this::isActiveImage)
                .sorted(Comparator.comparing(ProductImage::getSortOrder))
                .map(ProductImage::getImageUrl).toList()
        );
    }

    private String mapVariantImage(ProductVariant variant) {
        return variant.getImages().stream()
            .filter(this::isActiveImage)
            .sorted(Comparator.comparing(ProductImage::getSortOrder))
            .map(ProductImage::getImageUrl)
            .findFirst()
            .orElse(null);
    }

    private List<String> mapImages(Product product) {
        return product.getImages().stream()
            .filter(this::isActiveImage)
            .filter(image -> image.getVariant() == null || Boolean.TRUE.equals(image.getVariant().getActive()))
            .sorted(Comparator.comparing(ProductImage::getSortOrder))
            .map(ProductImage::getImageUrl)
            .toList();
    }

    private boolean isActiveImage(ProductImage image) {
        return image.getStatus() == null || image.getStatus() == ProductImageStatus.ACTIVE;
    }
}

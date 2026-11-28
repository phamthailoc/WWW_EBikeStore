package com.ebike.service.product;

import com.ebike.model.entity.product.Product;
import com.ebike.repository.product.ProductRepository;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Products inserted by SQL (the setup and seed files) have no {@code search_text}. At startup the rows where it is null are filled, so the
 * accent-insensitive search finds them. Products saved by the application get the text from the entity callbacks.
 */
@Component
public class ProductSearchTextBackfill {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProductSearchTextBackfill.class);

    private final ProductRepository productRepository;
    private final TransactionTemplate transactionTemplate;

    public ProductSearchTextBackfill(ProductRepository productRepository, PlatformTransactionManager transactionManager) {
        this.productRepository = productRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void fillMissingSearchText() {
        try {
            Integer filled = transactionTemplate.execute(status -> {
                List<Product> missing = productRepository.findBySearchTextIsNull();
                missing.forEach(Product::refreshSearchText);
                productRepository.saveAll(missing);
                return missing.size();
            });
            if (filled != null && filled > 0) {
                LOGGER.info("Filled search_text for {} product(s).", filled);
            }
        } catch (RuntimeException exception) {
            LOGGER.warn("Could not fill products.search_text; search by name may miss some products.", exception);
        }
    }
}

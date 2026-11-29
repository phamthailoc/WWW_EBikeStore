package com.ebike.qa.unit.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.ebike.model.entity.product.Product;
import com.ebike.repository.product.ProductRepository;
import com.ebike.service.product.ProductSearchTextBackfill;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

class ProductSearchTextBackfillTest {

    private static Product product(String name, String searchText) {
        Product product = new Product();
        product.setName(name);
        ReflectionTestUtils.setField(product, "searchText", searchText);
        return product;
    }

    @Test
    void nullAndOutOfDateRowsAreRefreshedAndCurrentRowsAreLeftAlone() {
        ProductRepository repository = mock(ProductRepository.class);
        Product missing = product("Xe điện", null);
        Product stale = product("Xe điện", "old text");
        Product current = product("Eco", "eco ");
        when(repository.findAll()).thenReturn(List.of(missing, stale, current));

        new ProductSearchTextBackfill(repository, mock(PlatformTransactionManager.class)).fillMissingSearchText();

        assertThat(missing.getSearchText()).isEqualTo("xe dien ");
        assertThat(stale.getSearchText()).isEqualTo("xe dien ");
        assertThat(current.getSearchText()).isEqualTo("eco ");
        verify(repository).saveAll(List.of(missing, stale));
    }

    @Test
    void nothingIsSavedWhenEveryRowIsCurrentAndAFailureDoesNotEscape() {
        ProductRepository repository = mock(ProductRepository.class);
        when(repository.findAll()).thenReturn(List.of(product("Eco", "eco ")));
        new ProductSearchTextBackfill(repository, mock(PlatformTransactionManager.class)).fillMissingSearchText();
        verify(repository).saveAll(List.of());

        ProductRepository broken = mock(ProductRepository.class);
        when(broken.findAll()).thenThrow(new IllegalStateException("db down"));
        new ProductSearchTextBackfill(broken, mock(PlatformTransactionManager.class)).fillMissingSearchText();
        verify(broken, never()).saveAll(anyIterable());
    }
}

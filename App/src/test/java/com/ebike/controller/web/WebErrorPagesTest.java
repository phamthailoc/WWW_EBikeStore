package com.ebike.controller.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.ebike.common.exception.ApiExceptionHandler;
import com.ebike.controller.product.ProductController;
import com.ebike.dto.product.response.ProductFilterOptionsDto;
import com.ebike.service.product.ProductService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.i18n.FixedLocaleResolver;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/**
 * M-03 / M-04: the HTML pages answer a bad address or query with a page (the normal header and a way back), while the REST API
 * keeps answering in JSON, whatever the Accept header says.
 */
class WebErrorPagesTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-23T03:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
    private final ProductService products = mock(ProductService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasename("messages");
        messages.setDefaultEncoding("UTF-8");
        messages.setFallbackToSystemLocale(false);
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        engine.setTemplateEngineMessageSource(messages);
        ThymeleafViewResolver views = new ThymeleafViewResolver();
        views.setTemplateEngine(engine);
        views.setCharacterEncoding("UTF-8");
        views.setContentType("text/html;charset=UTF-8");
        mvc = MockMvcBuilders
            .standaloneSetup(new StorefrontController(products, 14, CLOCK), new ProductController(products))
            .setControllerAdvice(new WebExceptionHandler(mock(ThemeModelAdvice.class)), new ApiExceptionHandler())
            .setViewResolvers(views)
            .setLocaleResolver(new FixedLocaleResolver(Locale.forLanguageTag("vi")))
            .build();
        when(products.getProductBySlug(anyString())).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy sản phẩm."));
        when(products.getFilterOptions()).thenReturn(new ProductFilterOptionsDto(List.of(), List.of("E_SCOOTER"), List.of()));
    }

    @Test
    void anUnknownProductPageIsAnHtmlPageWithTheHeaderAndAWayBack() throws Exception {
        String html = mvc.perform(get("/product/no-such-bike").accept(MediaType.TEXT_HTML))
            .andExpect(status().isNotFound())
            .andExpect(view().name("store/error"))
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
            .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("<header class=\"top storefront-top\">"), "the normal header");
        assertTrue(html.contains("Không tìm thấy sản phẩm."), "the reason");
        assertTrue(html.contains("href=\"/products\""), "a way back to the catalogue");
        assertFalse(html.trim().startsWith("{"));
    }

    @Test
    void theApiAnswersTheSameMissingProductInJson() throws Exception {
        mvc.perform(get("/api/v1/products/no-such-bike").accept(MediaType.ALL))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.message").value("Không tìm thấy sản phẩm."));
    }

    @Test
    void aWrongTypedQueryValueOnAPageShowsAnErrorPageNotJson() throws Exception {
        String html = mvc.perform(get("/products?page=abc"))
            .andExpect(status().isBadRequest())
            .andExpect(view().name("store/error"))
            .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("page"), "names the parameter");
        assertTrue(html.contains("<header class=\"top storefront-top\">"));
    }

    @Test
    void theApiKeepsItsJson400ForAWrongTypedValue() throws Exception {
        mvc.perform(get("/api/v1/products?minPrice=abc"))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void anUnknownVehicleTypeKeepsTheCataloguePageWithAnEmptyListAndANote() throws Exception {
        when(products.getProducts(any(), any(), any(), any(), any(), eq("XYZ"), any(), any(), any(), any(), any(), any()))
            .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bộ lọc loại xe không hợp lệ."));
        String html = mvc.perform(get("/products?vehicleType=XYZ"))
            .andExpect(status().isOk())
            .andExpect(view().name("store/products"))
            .andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("catalog-page"));
        assertTrue(html.contains("Bộ lọc loại xe không hợp lệ."));
        assertEquals(0, html.split("class=\"product\"", -1).length - 1, "no products listed");
    }

    @Test
    void anotherErrorOfTheCatalogueIsNotSwallowed() throws Exception {
        when(products.getProducts(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
            .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "Không được phép."));
        mvc.perform(get("/products")).andExpect(status().isForbidden()).andExpect(view().name("store/error"));
    }

    @Test
    void theHeaderLinksASignedInPersonToTheirWorkspaceAndHidesTheSignInLinks() {
        var customer = new org.springframework.security.authentication.TestingAuthenticationToken("c", "x", "ROLE_CUSTOMER");
        var manager = new org.springframework.security.authentication.TestingAuthenticationToken("m", "x", "ROLE_MANAGER");
        var admin = new org.springframework.security.authentication.TestingAuthenticationToken("a", "x", "ROLE_MANAGER", "ROLE_ADMIN");
        assertEquals("/customer", ThemeModelAdvice.homeOf(customer));
        assertEquals("/manager", ThemeModelAdvice.homeOf(manager));
        assertEquals("/admin", ThemeModelAdvice.homeOf(admin));
        assertEquals("/", ThemeModelAdvice.homeOf(new org.springframework.security.authentication.TestingAuthenticationToken("o", "x", "ROLE_OPERATOR")));
        assertEquals(null, ThemeModelAdvice.homeOf(null));
        assertEquals(null, ThemeModelAdvice.homeOf(new org.springframework.security.authentication.AnonymousAuthenticationToken("k", "anon", java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ANONYMOUS")))));
    }
}

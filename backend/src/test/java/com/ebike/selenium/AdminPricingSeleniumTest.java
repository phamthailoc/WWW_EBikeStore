package com.ebike.selenium;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.openqa.selenium.By;
import org.openqa.selenium.support.ui.ExpectedConditions;

/** UC-24: the registration service fee on the checkout page follows the fee the admin sets. */
@Tag("selenium")
@EnabledIfSystemProperty(named = "selenium.baseUrl", matches = "https?://.+")
class AdminPricingSeleniumTest extends StorefrontSeleniumTest {

    private static final By FEE_LINE = By.xpath("//div[contains(@class,'quote-line')][span[normalize-space()='Phí hồ sơ']]/strong");

    @Test
    void checkoutShowsRegistrationFeeSetByAdmin() throws Exception {
        String user = System.getProperty("selenium.adminUser", "");
        String password = System.getProperty("selenium.adminPassword", "");
        assumeTrue(!user.isBlank() && !password.isBlank(), "selenium.adminUser/selenium.adminPassword not set");
        HttpClient admin = newClient();
        call(admin, "POST", "/api/v1/auth/login", Map.of("usernameOrEmail", user, "password", password));

        JsonNode rule = null;
        for (JsonNode candidate : listOf(call(admin, "GET", "/api/v1/admin/pricing-rules", null))) {
            if ("REGISTRATION_SERVICE".equals(candidate.path("code").asText())) {
                rule = candidate;
            }
        }
        assumeTrue(rule != null, "database has no REGISTRATION_SERVICE rule; apply backend/database/update_pricing_rules.sql");
        long id = rule.path("id").asLong();
        String originalAmount = rule.path("amount").decimalValue().toPlainString();
        String originalStatus = rule.path("status").asText();
        try {
            // decision B3-1: the service fee must stay above zero; use a positive value different from the current one
            int fee = originalAmount.startsWith("653000") ? 654000 : 653000;
            call(admin, "PATCH", "/api/v1/admin/pricing-rules/" + id, Map.of("amount", fee, "status", "ACTIVE"));
            assertEquals(String.valueOf(fee), feeShownAtCheckout(), "checkout must show the new fee");

            IllegalStateException zero = assertThrows(IllegalStateException.class,
                () -> call(admin, "PATCH", "/api/v1/admin/pricing-rules/" + id, Map.of("amount", 0, "status", "ACTIVE")));
            assertTrue(zero.getMessage().contains("400") && zero.getMessage().contains("Phí dịch vụ hồ sơ phải lớn hơn 0."), zero.getMessage());
            assertEquals(String.valueOf(fee), feeShownAtCheckout(), "a refused zero leaves the fee unchanged");
        } finally {
            call(admin, "PATCH", "/api/v1/admin/pricing-rules/" + id, Map.of("amount", new java.math.BigDecimal(originalAmount), "status", originalStatus));
        }
    }

    /** Ticks the registration service at checkout and returns the digits of the "Phí hồ sơ" line. */
    private String feeShownAtCheckout() {
        openCheckoutWithOneBike();
        // Registration help is only offered when the bike is collected at a store.
        chooseStorePickup();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".registration-option")));
        By service = By.name("includeRegistrationService");
        if (!driver.findElement(service).isSelected()) {
            click(service);
        }
        wait.until(ExpectedConditions.presenceOfElementLocated(FEE_LINE));
        // The quote reloads after the checkbox changes; wait until the digits settle.
        wait.until(d -> !d.findElement(FEE_LINE).getText().replaceAll("[^0-9]", "").isBlank());
        String fee = driver.findElement(FEE_LINE).getText().replaceAll("[^0-9]", "");
        // The fee is charged per bike and the cart keeps the bikes of earlier calls: quote line = per-bike label x bikes in the cart.
        String perBike = driver.findElement(By.id("registrationServicePrice")).getText().replaceAll("[^0-9]", "");
        long bikes = ((Number) js("return window.KineticCart.read().reduce((n, i) => n + Number(i.quantity || 1), 0)")).longValue();
        assertEquals(Long.parseLong(perBike) * bikes, Long.parseLong(fee),
            "the fee line must be the per-bike fee times the " + bikes + " bike(s) in the cart");
        return perBike;
    }
}

package com.ebike.selenium;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import java.net.http.HttpClient;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.ExpectedConditions;

/**
 * Account ownership is independent of the contact email entered at checkout.
 * Legacy guest orders can still be linked through the existing OTP flow.
 *
 * <pre>
 * mvn test -Dtest=GuestOrderLinkSeleniumTest -Dselenium.baseUrl=http://localhost:8080 \
 *     -Dselenium.managerUser=... -Dselenium.managerPassword=...
 * </pre>
 * The manager account is used to cancel the guest order afterwards so its stock is returned.
 */
@Tag("selenium")
@EnabledIfSystemProperty(named = "selenium.baseUrl", matches = "https?://.+")
class GuestOrderLinkSeleniumTest extends StorefrontSeleniumTest {

    @Test
    void signingUpWithTheRecipientEmailDoesNotRevealAnotherAccountsOrders() throws Exception {
        HttpClient manager = managerApi();
        String victimEmail = "guest" + System.currentTimeMillis() + "@example.com";

        // The signed-in owner buys for a different recipient; email alone must not transfer ownership.
        placeOrder("PAY_LATER", victimEmail);
        wait.until(ExpectedConditions.urlContains("/checkout/success"));
        String orderNumber = wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".order-number"))).getText();

        try {
            // Someone else registers with that email address and signs in.
            String intruder = "intruder" + System.currentTimeMillis();
            HttpClient intruderApi = newClient();
            call(intruderApi, "POST", "/api/v1/auth/register", Map.of(
                "username", intruder, "email", victimEmail, "password", PASSWORD,
                "firstName", "Không", "lastName", "Phải chủ đơn"));
            call(intruderApi, "POST", "/api/v1/auth/login", Map.of("usernameOrEmail", intruder, "password", PASSWORD));

            for (JsonNode order : listOf(call(intruderApi, "GET", "/api/v1/orders", null))) {
                assertFalse(orderNumber.equals(order.path("orderNumber").asText()), "another account's order leaked through the API");
            }

            logIn(intruder, PASSWORD);
            driver.get(baseUrl + "/customer/orders");
            wait.until(d -> d.findElement(By.id("loading")).getAttribute("hidden") != null);
            assertFalse(driver.findElement(By.tagName("main")).getText().contains(orderNumber), "another account's order leaked into My orders");
        } finally {
            cancelAsManager(manager, orderNumber);
        }
    }

    @Test
    void myOrdersOffersToLinkGuestOrdersAndExplainsWhenEmailCannotBeSent() {
        driver.get(baseUrl + "/customer/orders");
        WebElement link = wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("link-guest-orders")));
        click(link);
        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("dialog.kinetic-dialog[open] [data-dialog-ok]"))).click();

        // Without SMTP the OTP cannot be sent; the page must say so instead of linking anything.
        // With SMTP configured a code prompt appears instead, which this test cannot read.
        String message = wait.until(d -> {
            if (!d.findElements(By.cssSelector("dialog.kinetic-dialog[open]")).isEmpty()) {
                d.findElement(By.cssSelector("dialog.kinetic-dialog[open] [data-dialog-cancel]")).click();
                return "otp-prompt";
            }
            WebElement notice = d.findElement(By.id("notice"));
            return notice.isDisplayed() && !notice.getText().isBlank() ? notice.getText() : null;
        });
        assertTrue(message.equals("otp-prompt") || message.contains("Chưa gửi được mã xác minh"), "unexpected result: " + message);
    }

    private void cancelAsManager(HttpClient manager, String orderNumber) throws Exception {
        for (JsonNode order : listOf(call(manager, "GET", "/api/v1/orders", null))) {
            if (orderNumber.equals(order.path("orderNumber").asText())) {
                call(manager, "PATCH", "/api/v1/orders/" + order.path("id").asLong() + "/status",
                    Map.of("status", "CANCELLED", "reason", "Selenium test cleanup"));
                return;
            }
        }
    }
}

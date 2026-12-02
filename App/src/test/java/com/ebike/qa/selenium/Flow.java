package com.ebike.qa.selenium;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.Map;

/** Moves orders through their life by API, so that UI tests can start from the state they want to look at. */
public final class Flow {
    private Flow() { }

    private record Buyer(Api api, String email) { }

    private static Buyer buyer() {
        String name = QaConfig.uniqueUsername();
        String email = name + "@example.com";
        Api api = new Api();
        Api.Reply registered = api.post("/api/v1/auth/register", Map.of(
            "username", name, "email", email, "password", QaConfig.get("customer.password"),
            "firstName", "QA", "lastName", "Customer"));
        if (registered.status() != 201) throw new IllegalStateException("customer fixture: " + registered.status());
        return new Buyer(api.login(name, QaConfig.get("customer.password")), email);
    }

    public static JsonNode customerOrder(String paymentMethod) {
        Buyer buyer = buyer();
        return buyer.api().placeOrder("Khách Kiểm Thử", buyer.email(), Shop.buySlug(), 1, paymentMethod);
    }

    public static JsonNode customerPickupOrder() {
        Buyer buyer = buyer();
        ObjectNode body = Api.orderBody("Khách Nhận Xe", buyer.email(), "0901234567", buyer.api().product(Shop.buySlug()), 1, "PAY_LATER");
        body.put("deliveryMethod", "STORE_PICKUP").putNull("province").putNull("detailedAddress").put("pickupShowroomId", 1);
        Api.Reply r = buyer.api().post("/api/v1/orders", body);
        if (r.status() >= 300) throw new IllegalStateException(r.status() + " " + r.body());
        return r.json();
    }

    public static void status(Api manager, JsonNode order, String status) {
        Api.Reply r = manager.send("PATCH", "/api/v1/orders/" + order.get("id").asLong() + "/status", status.equals("CANCELLED") ? Map.of("status", status, "reason", "QA huy don") : Map.of("status", status));
        if (r.status() >= 300) throw new IllegalStateException("status " + status + ": " + r.status() + " " + r.body());
    }

    /** Frame and engine numbers for every bike of the order; returns the first frame number. */
    public static String units(Api manager, JsonNode order) {
        String stamp = Long.toString(System.nanoTime() % 100_000_000_000L);
        var units = Api.JSON.createArrayNode();
        String first = null;
        for (JsonNode item : order.get("items")) {
            for (int i = 0; i < item.get("quantity").asInt(); i++) {
                String frame = "QAFR" + stamp + i;
                if (first == null) first = frame;
                units.addObject().put("orderItemId", item.get("id").asLong()).put("frameNumber", frame).put("engineNumber", "QAEN" + stamp + i);
            }
        }
        Api.Reply r = manager.send("PUT", "/api/v1/manager/orders/" + order.get("id").asLong() + "/units", Api.JSON.createObjectNode().set("units", units));
        if (r.status() >= 300) throw new IllegalStateException("units: " + r.status() + " " + r.body());
        return first;
    }

    /** The manager marks the payment of the order as collected (a pay-later order is paid at the door; a bike is handed over only once it is paid). */
    public static void confirmPayment(Api manager, JsonNode order) {
        JsonNode payments = manager.get("/api/v1/manager/payments?search=" + order.get("orderNumber").asText()).json();
        Api.Reply r = manager.send("PATCH", "/api/v1/manager/payments/" + payments.get(0).get("id").asLong() + "/confirm", Map.of());
        if (r.status() >= 300) throw new IllegalStateException("confirm payment: " + r.status() + " " + r.body());
    }

    /** Confirms, processes, numbers, ships, collects the payment and delivers a home-delivery order; returns the frame number. */
    public static String deliver(JsonNode order) {
        Api manager = Api.staff("manager");
        status(manager, order, "CONFIRMED");
        status(manager, order, "PROCESSING");
        String frame = units(manager, order);
        status(manager, order, "SHIPPED");
        confirmPayment(manager, order);
        status(manager, order, "DELIVERED");
        return frame;
    }
}

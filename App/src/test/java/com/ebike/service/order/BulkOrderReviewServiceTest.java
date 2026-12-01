package com.ebike.service.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import com.ebike.model.entity.auth.User;
import com.ebike.model.entity.order.*;
import com.ebike.model.entity.product.Product;
import com.ebike.model.entity.product.ProductSpecification;
import com.ebike.model.entity.product.VehicleType;
import com.ebike.repository.order.OrderRepository;
import com.ebike.repository.order.OrderBulkVerificationRepository;
import com.ebike.service.admin.AuditLogService;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

class BulkOrderReviewServiceTest {
    OrderRepository orders=mock(OrderRepository.class);
    OrderBulkVerificationRepository verifications=mock(OrderBulkVerificationRepository.class);
    BulkOrderReviewService service=new BulkOrderReviewService(orders,verifications,mock(AuditLogService.class),"Asia/Ho_Chi_Minh");
    List<Order> recent=new ArrayList<>();
    Map<Long,OrderBulkVerification> saved=new HashMap<>();
    final LocalDateTime now=LocalDateTime.of(2026,12,2,7,0);

    @BeforeEach void setup(){
        ReflectionTestUtils.setField(service,"clock",Clock.fixed(Instant.parse("2026-12-02T00:00:00Z"),ZoneId.of("Asia/Ho_Chi_Minh")));
        when(orders.findForBulkReview(any(),any())).thenAnswer(call->recent);
        when(orders.findLockedById(anyLong())).thenAnswer(call->recent.stream().filter(o->o.getId().equals(call.getArgument(0))).findFirst());
        when(verifications.findAllById(any())).thenAnswer(call->new ArrayList<>(saved.values()));
        when(verifications.findById(anyLong())).thenAnswer(call->Optional.ofNullable(saved.get(call.getArgument(0))));
        when(verifications.save(any())).thenAnswer(call->{OrderBulkVerification value=call.getArgument(0);saved.put(value.getOrderId(),value);return value;});
    }
    Order order(long id,Long userId,String phone,int quantity,int hoursAgo){
        Order o=new Order();o.setId(id);o.setOrderNumber("ORD-"+id);o.setStatus(OrderStatus.PENDING);
        ReflectionTestUtils.setField(o,"createdAt",now.minusHours(hoursAgo));
        if(userId!=null){User user=new User();user.setId(userId);o.setUser(user);}
        Shipment shipment=new Shipment();shipment.setPhoneNumber(phone);o.setShipment(shipment);
        Product p=new Product();ProductSpecification specification=new ProductSpecification();specification.setVehicleType(VehicleType.E_BIKE);p.setSpecification(specification);
        OrderItem item=new OrderItem();item.setProduct(p);item.setQuantity(quantity);o.getItems().add(item);recent.add(o);return o;
    }
    @Test void fourBikesDoNotWarnButFiveInOneOrderDo(){
        Order o=order(1,1L,"0901234567",4,0);
        assertThat(service.currentReviews()).isEmpty();
        o.getItems().iterator().next().setQuantity(5);
        assertThat(service.currentReviews().get(1L).vehiclesIn24Hours()).isEqualTo(5);
        assertThat(service.currentReviews().get(1L).requiresVerification()).isTrue();
    }
    @Test void severalOrdersAndDifferentModelsCountTogetherByAccount(){
        order(1,1L,"0901111111",2,2);order(2,1L,"0902222222",3,1);
        assertThat(service.currentReviews()).hasSize(2);
        assertThat(service.currentReviews().get(1L).vehiclesIn24Hours()).isEqualTo(5);
    }
    @Test void phoneMatchesGuestsAndOtherAccountsAndIsNormalized(){
        order(1,null,"090 123 4567",2,2);order(2,2L,"+84901234567",3,1);
        assertThat(service.currentReviews().get(1L).vehiclesIn24Hours()).isEqualTo(5);
    }
    @Test void matchingBothAccountAndPhoneDoesNotCountAnOrderTwice(){
        order(1,1L,"0901234567",2,2);order(2,1L,"0901234567",2,1);
        assertThat(service.currentReviews()).isEmpty();
    }
    @Test void unrelatedBuyersAndMissingGuestPhonesAreNotGrouped(){
        order(1,1L,"0901111111",3,0);order(2,2L,"0902222222",3,0);
        order(3,null,null,3,0);order(4,null,null,3,0);
        assertThat(service.currentReviews()).isEmpty();
    }
    @Test void cancelledOldAndFutureOrdersAreExcluded(){
        order(1,1L,"0901234567",2,0);
        order(2,1L,"0901234567",3,0).setStatus(OrderStatus.CANCELLED);
        order(3,1L,"0901234567",3,25);order(4,1L,"0901234567",3,-1);
        assertThat(service.currentReviews()).isEmpty();
    }
    @Test void exactlyTwentyFourHoursIsIncluded(){
        order(1,1L,"0901234567",2,0);order(2,1L,"0901234567",3,24);
        assertThat(service.currentReviews()).hasSize(2);
    }
    @Test void batteriesAccessoriesAndMissingSpecificationDoNotCountAsVehicles(){
        Order o=order(1,1L,"0901234567",5,0);
        Product product=o.getItems().iterator().next().getProduct();
        product.getSpecification().setVehicleType(VehicleType.BATTERY);
        assertThat(service.currentReviews()).isEmpty();
        product.getSpecification().setVehicleType(VehicleType.ACCESSORY);
        assertThat(service.currentReviews()).isEmpty();
        product.setSpecification(null);assertThat(service.currentReviews()).isEmpty();
    }
    @Test void verificationIsSavedWithoutChangingOrderOrPaymentAndIsIdempotent(){
        Order o=order(1,1L,"0901234567",5,0);
        var first=service.verify(1L,"manager.user");
        assertThat(first.verified()).isTrue();assertThat(first.verifiedBy()).isEqualTo("manager.user");
        assertThat(service.currentReviews().get(1L).requiresVerification()).isFalse();
        assertThat(service.verify(1L,"other.staff").verifiedBy()).isEqualTo("manager.user");
        assertThat(o.getStatus()).isEqualTo(OrderStatus.PENDING);
    }
    @Test void aNewPurchaseRequiresVerificationAgain(){
        order(1,1L,"0901234567",5,1);service.verify(1L,"manager.user");
        order(2,1L,"0901234567",1,0);
        assertThat(service.currentReviews().get(1L).requiresVerification()).isTrue();
        assertThat(service.currentReviews().get(1L).vehiclesIn24Hours()).isEqualTo(6);
    }
    @Test void cancellationDropsTheWarningWhenTotalFallsBelowFive(){
        order(1,1L,"0901234567",2,1);Order other=order(2,1L,"0901234567",3,0);
        assertThat(service.currentReviews()).hasSize(2);
        other.setStatus(OrderStatus.CANCELLED);assertThat(service.currentReviews()).isEmpty();
    }
    @Test void cannotVerifyAnUnknownOrBelowThresholdOrder(){
        assertThatThrownBy(()->service.verify(99L,"staff")).isInstanceOf(ResponseStatusException.class);
        order(1,1L,"0901234567",4,0);
        assertThatThrownBy(()->service.verify(1L,"staff")).isInstanceOf(ResponseStatusException.class);
    }
}

package tn.souktn.delivery.dto;

import tn.souktn.delivery.entity.Delivery;

public record DeliveryDetailsResponse(
        Delivery delivery,
        PaymentDto payment
) {
}

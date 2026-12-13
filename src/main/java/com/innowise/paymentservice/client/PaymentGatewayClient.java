package com.innowise.paymentservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "paymentGateway", url = "${application.client.payment-gateway.url}")
public interface PaymentGatewayClient {

    @GetMapping(value = "/integers/", params = {
            "num=1", "min=1", "max=100", "col=1", "base=10", "format=plain", "rnd=new"
    })
    String getRandomNumber();
}

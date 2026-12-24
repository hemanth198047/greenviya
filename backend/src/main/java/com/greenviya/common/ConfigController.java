package com.greenviya.common;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ConfigController {
    private final AppProperties props;
    private final com.greenviya.market.PaymentProvider payments;

    public ConfigController(AppProperties props, com.greenviya.market.PaymentProvider payments) {
        this.props = props;
        this.payments = payments;
    }

    @GetMapping("/api/v1/config/public")
    Map<String, Object> publicConfig() {
        return Map.of("productName", props.productName(), "tagline", props.tagline(),
                "paymentsEnabled", payments.configured(),
                "weatherEnabled", !"none".equalsIgnoreCase(props.weather().provider()),
                "aiEnabled", !"none".equalsIgnoreCase(props.ai().provider()) && !props.ai().model().isBlank());
    }
}

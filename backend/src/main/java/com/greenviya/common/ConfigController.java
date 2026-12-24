package com.greenviya.common;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ConfigController {
    private final AppProperties props;

    public ConfigController(AppProperties props) { this.props = props; }

    @GetMapping("/api/v1/config/public")
    Map<String, Object> publicConfig() {
        return Map.of("productName", props.productName(), "tagline", props.tagline(),
                "weatherEnabled", !"none".equalsIgnoreCase(props.weather().provider()),
                "aiEnabled", !"none".equalsIgnoreCase(props.ai().provider()) && !props.ai().model().isBlank());
    }
}

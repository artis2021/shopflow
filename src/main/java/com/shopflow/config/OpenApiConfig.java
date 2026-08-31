package com.shopflow.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Publishes API metadata for the Swagger UI served at /swagger-ui.html. */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI shopFlowOpenAPI() {
        return new OpenAPI().info(new Info()
                .title("ShopFlow API")
                .version("0.1.0")
                .description("E-commerce checkout backend that never oversells and never double-charges.")
                .contact(new Contact().name("Arti Sahu").email("upasnagupta3333@gmail.com"))
                .license(new License().name("MIT")));
    }
}

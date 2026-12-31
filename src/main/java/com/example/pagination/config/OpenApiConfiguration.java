package com.example.pagination.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {

    @Bean
    OpenAPI productPaginationOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Product Pagination API")
                        .version("v1")
                        .description("""
                                REST endpoints demonstrating page, offset, keyset, and bidirectional
                                cursor pagination for products. All endpoints support category, status,
                                price-range filters, and whitelisted sorting.
                                """));
    }
}

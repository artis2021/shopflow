package com.shopflow.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopflow.product.dto.ProductResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Wires a {@link RedisTemplate} that stores product catalog entries as JSON.
 *
 * <p>Keys are plain strings so they are readable with redis-cli, and values are
 * serialized {@link ProductResponse} objects. Storing the response DTO (not the
 * JPA entity) keeps the cache free of Hibernate proxies and lazy associations.
 */
@Configuration
public class RedisConfig {

    @Bean
    public RedisTemplate<String, ProductResponse> productRedisTemplate(
            RedisConnectionFactory connectionFactory, ObjectMapper objectMapper) {

        RedisTemplate<String, ProductResponse> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        Jackson2JsonRedisSerializer<ProductResponse> valueSerializer =
                new Jackson2JsonRedisSerializer<>(objectMapper, ProductResponse.class);

        template.setKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(valueSerializer);
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setHashValueSerializer(valueSerializer);
        template.afterPropertiesSet();
        return template;
    }
}

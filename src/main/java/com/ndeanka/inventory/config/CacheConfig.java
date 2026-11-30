package com.ndeanka.inventory.config;

import com.ndeanka.inventory.item.dtos.ItemResponse;
import java.time.Duration;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

  static final String KEY_PREFIX = "inventory:";

  @Bean
  RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory, JsonMapper mapper) {
    JacksonJsonRedisSerializer<ItemResponse> values =
        new JacksonJsonRedisSerializer<>(mapper, ItemResponse.class);
    RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig()
        .entryTtl(Duration.ofMinutes(5))
        .disableCachingNullValues()
        .prefixCacheNameWith(KEY_PREFIX)
        .serializeKeysWith(
            RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer()))
        .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(values));

    return RedisCacheManager.builder(connectionFactory).cacheDefaults(defaults).build();
  }

  /** A Redis outage or an unreadable entry degrades to a database read instead of a failed request. */
  @Override
  public CacheErrorHandler errorHandler() {
    return new LoggingCacheErrorHandler();
  }
}

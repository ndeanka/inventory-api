package com.ndeanka.inventory.config;

import com.ndeanka.inventory.item.dtos.ItemResponse;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import tools.jackson.databind.json.JsonMapper;

/**
 * The caching advisor runs after method security, so a cache hit is still authorized, and outside
 * the transaction interceptor, so entries are evicted only after the commit.
 */
@Configuration
@EnableCaching(order = CacheConfig.CACHE_ORDER)
public class CacheConfig implements CachingConfigurer {

  static final int CACHE_ORDER = Ordered.LOWEST_PRECEDENCE - 100;
  static final String KEY_PREFIX = "inventory:";

  @Bean
  RedisCacheManager cacheManager(
      RedisConnectionFactory connectionFactory,
      JsonMapper mapper,
      @Value("${app.cache.items-ttl}") Duration itemsTtl) {
    JacksonJsonRedisSerializer<ItemResponse> values =
        new JacksonJsonRedisSerializer<>(mapper, ItemResponse.class);
    RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig()
        .entryTtl(itemsTtl)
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

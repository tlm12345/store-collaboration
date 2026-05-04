package com.tlm.storecollab.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;

@Configuration
@EnableCaching
public class RedisCacheConfig {

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {

        // 1. 定义默认的序列化配置 (所有缓存共用)
        RedisCacheConfiguration defaultSerializationConfig = RedisCacheConfiguration.defaultCacheConfig()
                .serializeKeysWith(RedisSerializationContext.SerializationPair.fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(new GenericJackson2JsonRedisSerializer()))
                .disableCachingNullValues();

        // 2. 构建 CacheManager
        RedisCacheManager.RedisCacheManagerBuilder builder = RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaultSerializationConfig.entryTtl(Duration.ofMinutes(30))); // 设置默认过期时间 30 分钟

        // 3. 为特定的缓存名称配置不同的过期时间
        // 格式：builder.withCacheConfiguration("cacheName", specificConfig)

        // users 缓存：过期时间 10 分钟
        builder.withCacheConfiguration("users",
                defaultSerializationConfig.entryTtl(Duration.ofMinutes(10)));

        // products 缓存：过期时间 1 小时
        builder.withCacheConfiguration("products",
                defaultSerializationConfig.entryTtl(Duration.ofHours(1)));

        // config 缓存：过期时间 1 天
        builder.withCacheConfiguration("config",
                defaultSerializationConfig.entryTtl(Duration.ofDays(1)));

        // 用户查询相似图片延迟 缓存：过期时间 10 秒
        builder.withCacheConfiguration("picture.simPic",
                defaultSerializationConfig.entryTtl(Duration.ofSeconds(10)));

        return builder.build();
    }
}

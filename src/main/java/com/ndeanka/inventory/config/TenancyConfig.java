package com.ndeanka.inventory.config;

import com.ndeanka.inventory.tenancy.TenantAwareJpaTransactionManager;
import com.ndeanka.inventory.tenancy.TenantContextHolder;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
public class TenancyConfig {

  @Bean
  TenantContextHolder tenantContextHolder() {
    return new TenantContextHolder();
  }

  @Bean
  PlatformTransactionManager transactionManager(
      EntityManagerFactory entityManagerFactory, TenantContextHolder tenants) {
    return new TenantAwareJpaTransactionManager(entityManagerFactory, tenants);
  }
}

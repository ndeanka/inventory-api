package com.ndeanka.inventory.tenancy;

import jakarta.persistence.EntityManagerFactory;
import java.util.UUID;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Binds the organization for row-level security when a transaction starts. {@code set_config(..., true)}
 * is transaction-local, so the setting cannot leak to the next borrower of a pooled connection.
 */
public class TenantAwareJpaTransactionManager extends JpaTransactionManager {

  static final String ORGANIZATION_SETTING = "app.current_org";

  private final TenantContextHolder tenants;

  public TenantAwareJpaTransactionManager(
      EntityManagerFactory entityManagerFactory, TenantContextHolder tenants) {
    super(entityManagerFactory);
    this.tenants = tenants;
  }

  @Override
  protected void doBegin(Object transaction, TransactionDefinition definition) {
    super.doBegin(transaction, definition);
    tenants.current().ifPresent(tenant -> bindOrganization(tenant.organizationId()));
  }

  private void bindOrganization(UUID organizationId) {
    EntityManagerHolder holder =
        (EntityManagerHolder)
            TransactionSynchronizationManager.getResource(obtainEntityManagerFactory());
    holder.getEntityManager()
        .createNativeQuery("select set_config(?1, ?2, true)")
        .setParameter(1, ORGANIZATION_SETTING)
        .setParameter(2, organizationId.toString())
        .getSingleResult();
  }
}

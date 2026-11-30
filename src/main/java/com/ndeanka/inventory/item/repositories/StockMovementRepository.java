package com.ndeanka.inventory.item.repositories;

import com.ndeanka.inventory.item.entities.StockMovement;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockMovementRepository extends JpaRepository<StockMovement, UUID> {}

package com.pricepulse.pricepulse_backend.infrastructure.persistence.repository;

import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.CanonicalProduct;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CanonicalProductRepository extends JpaRepository<CanonicalProduct,Long> {

    List<CanonicalProduct> findByBrandIgnoreCase(String brand);
    List<CanonicalProduct> findByCategoryIgnoreCase(String category);
    List<CanonicalProduct> findByCategoryIgnoreCaseAndBrandIgnoreCase(String category, String brand);

}
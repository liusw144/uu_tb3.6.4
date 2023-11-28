package org.thingsboard.server.dao.sql.product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import org.thingsboard.server.common.data.notification.NotificationStatus;
import org.thingsboard.server.common.data.product.ProductInfo;
import org.thingsboard.server.common.data.product.ProductKind;
import org.thingsboard.server.common.data.product.ProductManufactor;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ProductManufactorRepository extends JpaRepository<ProductManufactor, Long> {
    Page<ProductManufactor> findByCompanyContactLikeOrCompanyNameLikeOrContactPhoneLike(String companyContact, String companyName, String contactPhone,Pageable pageable);
}

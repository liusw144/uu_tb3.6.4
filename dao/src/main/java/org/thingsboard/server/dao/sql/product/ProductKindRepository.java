package org.thingsboard.server.dao.sql.product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import org.thingsboard.server.common.data.notification.NotificationStatus;
import org.thingsboard.server.common.data.product.Product;
import org.thingsboard.server.common.data.product.ProductInfo;
import org.thingsboard.server.common.data.product.ProductKind;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface ProductKindRepository extends JpaRepository<ProductKind, Long> {
    //修改可以调用save() 存入先前的主键id

    //调用原生sql 或jpql,hsql
    List<ProductKind> findByFatherKindAndRootLevelOrderByKindIdxAsc(String fatherKind, Integer rootLevel);//根据rootLevel层级和负层级查找

    Page<ProductKind> findByRootLevelAndKindNameLike(Integer rootLevel,String kindName,Pageable pageable);//根据rootLevel层级和负层级查找
    Page<ProductKind> findByRootLevel(Integer rootLevel,Pageable pageable);//根据rootLevel层级和负层级查找


    @Transactional
    @Modifying
    @Query(value = "DELETE FROM ProductKind p WHERE p.fatherKind=:fatherKind")
    void deleteByFatherKind(String fatherKind);


}

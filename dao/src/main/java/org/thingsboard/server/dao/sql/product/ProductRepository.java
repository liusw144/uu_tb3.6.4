package org.thingsboard.server.dao.sql.product;

import org.hibernate.annotations.Type;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import org.thingsboard.server.common.data.TimestampConvert;
import org.thingsboard.server.common.data.notification.NotificationStatus;
import org.thingsboard.server.common.data.product.Product;
import org.thingsboard.server.common.data.product.ProductInfo;

import javax.persistence.Convert;
import javax.persistence.EntityManager;
import java.util.Map;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, Long> {
    //修改可以调用save() 存入先前的主键id

    //调用原生sql 或jpql,hsql

    @Modifying
    @Transactional
    @Query(nativeQuery = true, value = "UPDATE yys_product set prod_name=:prodName," +
            "prod_company=:prodCompany," +
            "prod_model=:prodModel," +
            "prod_kind=:prodKind," +
            "prod_type=:prodType," +
            "net_type=:netType," +
            "net_connect_type=:netConnectType," +
            "transport_protocol=:transportProtocol," +
            "prod_desc=:prodDesc," +
            "prod_pic=:prodPic," +
            "updated_by=:updatedBy," +
            "updated_time=:updatedTime," +
            "publish_staus=:publishStaus," +
            "cert_way=:certWay," +
            "remark=:remark" +
            " where prod_id=:id")
    int updateProductByProdId(@Param("prodName") String prodName,
                              @Param("prodCompany") String prodCompany,
                              @Param("prodModel") String prodModel,
                              @Param("prodKind") String prodKind,
                              @Param("prodType") String prodType,
                              @Param("netType") String netType,
                              @Param("netConnectType") String netConnectType,
                              @Param("transportProtocol") String transportProtocol,
                              @Param("prodDesc") String prodDesc,
                              @Param("prodPic") String prodPic,
                              @Param("updatedBy") String updatedBy,
                              @Param("updatedTime") Long updatedTime,
                              @Param("publishStaus") String publishStaus,
                              @Param("certWay") String certWay,
                              @Param("remark") String remark,
                              @Param("id") Long id);

    @Modifying
    @Transactional
    @Query(nativeQuery = true, value = "UPDATE yys_product set prod_name=:prodName," +
            "prod_company=:prodCompany," +
            "prod_model=:prodModel," +
            "prod_kind=:prodKind," +
            "prod_type=:prodType," +
            "net_type=:netType," +
            "net_connect_type=:netConnectType," +
            "transport_protocol=:transportProtocol," +
            "prod_desc=:prodDesc," +
            "prod_pic=:prodPic," +
            "updated_by=:updatedBy," +
            "updated_time=:updatedTime," +
            "publish_staus=:publishStaus," +
            "cert_way=:certWay," +
            "remark=:remark" +
            " where prod_id=:prodId")
    int updateProductByMap(Map map);

    @Modifying
    @Transactional
    @Query("UPDATE NotificationEntity n SET n.status = :status " +
            "WHERE n.id = :id AND n.recipientId = :recipientId AND n.status <> :status")
    int updateStatusByIdAndRecipientId(@Param("id") UUID id,
                                       @Param("recipientId") UUID recipientId,
                                       @Param("status") NotificationStatus status);


//    @Query(value = "SELECT p,COUNT(d.prodId) as prodNum FROM Product p LEFT JOIN DeviceEntity d ON  d.prodId=p.prodId " +
//            "WHERE p.prodName LIKE CONCAT('%', :textSearch, '%') " +
//            "OR p.prodCompany LIKE CONCAT('%', :textSearch, '%')" +
//            "GROUP BY prodId ORDER BY prodId ASC"
////            countQuery=""+"SELECT COUNT(*) FROM yys_product"
//
//    )
//    Page<Product> selectList(@Param("textSearch") String textSearch, Pageable pageable);


    @Query(value = "SELECT new org.thingsboard.server.common.data.product.ProductInfo(COUNT(d.prodId), p) " +
            "FROM Product p LEFT JOIN DeviceEntity d ON d.prodId = CONCAT('', p.prodId) " +
            "WHERE :textSearch IS NULL OR :textSearch = '' OR p.prodName LIKE CONCAT('%', :textSearch, '%') " +
            "OR p.prodCompany LIKE CONCAT('%', :textSearch, '%') GROUP BY p",
            countQuery = "SELECT COUNT(p) FROM Product p WHERE :textSearch IS NULL OR :textSearch = '' " +
                    "OR p.prodName LIKE CONCAT('%', :textSearch, '%') OR p.prodCompany LIKE CONCAT('%', :textSearch, '%')")
    Page<ProductInfo> selectList(@Param("textSearch") String textSearch, Pageable pageable);


    @Query(nativeQuery = true,
            value = "SELECT p.*, COUNT(d.prod_id) AS prod_num FROM yys_product p LEFT JOIN device d ON d.prod_id=p.prod_id " +
                    "WHERE IF(COALESCE(:textSearch, '') != '', p.prod_name LIKE CONCAT('%', :textSearch, '%') " +
                    "OR p.prod_company LIKE CONCAT('%', :textSearch, '%'), 1=1) GROUP BY p.prod_id",
            countQuery = "SELECT COUNT(*) FROM yys_product p WHERE IF(COALESCE(:textSearch, '') != '', " +
                    "p.prod_name LIKE CONCAT('%', :textSearch, '%') OR p.prod_company LIKE CONCAT('%', :textSearch, '%'), 1=1)")
    Page<Map<String,Object>> selectList1(@Param("textSearch") String textSearch, Pageable pageable);

    @Query(value = "SELECT new org.thingsboard.server.common.data.product.ProductInfo(COUNT(d.prodId), p) " +
            "FROM Product p LEFT JOIN DeviceEntity d ON d.prodId = CONCAT('', p.prodId) " +
            "WHERE :textSearch IS NULL OR :textSearch = '' OR p.prodName LIKE CONCAT('%', :textSearch, '%') " +
            "OR p.prodCompany LIKE CONCAT('%', :textSearch, '%') GROUP BY p",
            countQuery = "SELECT COUNT(p) FROM Product p WHERE :textSearch IS NULL OR :textSearch = '' " +
                    "OR p.prodName LIKE CONCAT('%', :textSearch, '%') OR p.prodCompany LIKE CONCAT('%', :textSearch, '%')")
    Page<ProductInfo> selectList2(@Param("textSearch") String textSearch, Pageable pageable);


    @Query(value = "SELECT new org.thingsboard.server.common.data.product.ProductInfo(COUNT(d.prodId), p) " +
            "FROM Product p LEFT JOIN DeviceEntity d ON d.prodId = CONCAT('', p.prodId) " +
            "WHERE :textSearch IS NULL OR :textSearch = '' OR p.prodName LIKE CONCAT('%', :textSearch, '%') " +
            "OR p.prodCompany LIKE CONCAT('%', :textSearch, '%') GROUP BY p",
            countQuery = "SELECT COUNT(p) FROM Product p WHERE :textSearch IS NULL OR :textSearch = '' " +
                    "OR p.prodName LIKE CONCAT('%', :textSearch, '%') OR p.prodCompany LIKE CONCAT('%', :textSearch, '%')")
    Page<ProductInfo> selectList4(@Param("textSearch") String textSearch, Pageable pageable);

}

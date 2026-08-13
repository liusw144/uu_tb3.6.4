/**
 * Copyright © 2016-2024 The Thingsboard Authors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 */
package org.thingsboard.server.dao.sql.product;

import org.junit.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.thingsboard.server.common.data.product.Product;
import org.thingsboard.server.common.data.product.ProductInfo;
import org.thingsboard.server.dao.service.AbstractServiceTest;
import org.thingsboard.server.dao.service.DaoSqlTest;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DaoSqlTest
public class ProductRepositoryTest extends AbstractServiceTest {

    @Autowired
    private ProductRepository productRepository;

    @Test
    public void shouldPersistAndSearchProductOnSupportedMySqlVersions() {
        Product product = new Product();
        product.setProdId(1001L);
        product.setProdName("MySQL compatible product");
        product.setProdCompany("ThingsBoard");
        product = productRepository.saveAndFlush(product);

        assertThat(productRepository.findById(product.getProdId())).contains(product);

        Page<ProductInfo> products = productRepository.selectList("compatible", PageRequest.of(0, 10));
        assertThat(products.getTotalElements()).isOne();
        assertThat(products.getContent().get(0).getProdNum()).isZero();
        assertThat(products.getContent().get(0).getProduct().getProdId()).isEqualTo(product.getProdId());

        Page<Map<String, Object>> nativeProducts = productRepository.selectList1("", PageRequest.of(0, 10));
        assertThat(nativeProducts.getTotalElements()).isOne();
        assertThat(nativeProducts.getContent().get(0)).containsKey("prod_num");

        productRepository.delete(product);
        productRepository.flush();
        assertThat(productRepository.findById(product.getProdId())).isEmpty();
    }
}

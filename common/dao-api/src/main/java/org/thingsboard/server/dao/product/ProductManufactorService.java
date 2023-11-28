package org.thingsboard.server.dao.product;

import org.springframework.data.domain.Page;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.common.data.product.Product;
import org.thingsboard.server.common.data.product.ProductInfo;
import org.thingsboard.server.common.data.product.ProductManufactor;

import java.util.Map;

public interface ProductManufactorService {

    ProductManufactor addOne(ProductManufactor productManufactor);

    ProductManufactor findOne(Long prodanufactorId);

    PageData<ProductManufactor> findAll(PageLink pageLink);

    ProductManufactor modifyProductManufactor(ProductManufactor productManufactor);

    PageData<ProductManufactor>findListConditionalQuery(PageLink pageLink);


}

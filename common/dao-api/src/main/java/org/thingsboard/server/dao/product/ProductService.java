package org.thingsboard.server.dao.product;

import org.springframework.data.domain.Page;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.common.data.product.Product;
import org.thingsboard.server.common.data.product.ProductInfo;

import java.util.Map;

public interface ProductService {

    Product addOne(Product product);

    Product findOne(Long prodId);

    PageData<Product> findAll(PageLink pageLink);

    PageData<ProductInfo> findList(PageLink pageLink);

    Page<Map<String, Object>> findList1(PageLink pageLink);

    Product modifyProduct(Product product);

    Product ModifyByDynamic(Product product);

    Product saveOrUpdate(Product product);

    PageData<ProductInfo>  findList2(PageLink pageLink);

    PageData<ProductInfo>  findList4(PageLink pageLink);

}

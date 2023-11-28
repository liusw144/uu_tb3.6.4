package org.thingsboard.server.dao.product;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.common.data.product.ProductInfo;
import org.thingsboard.server.common.data.product.ProductKind;

import java.util.List;
import java.util.Map;

public interface ProductKindService {

    //新增或更新
    ProductKind addOne(ProductKind productKind);

    List<ProductKind> saveList(List<ProductKind> productKindList);

    ProductKind findOne(Long prodKindId);

    List<ProductKind> findProductKind(String fatherKind, Integer rootLevel);

    //删除包含删除当前级 以及 所有子级
    void deleteOne(Long prodKindId);

    PageData<ProductKind> findList(Integer rootLevel,PageLink pageLink);


}

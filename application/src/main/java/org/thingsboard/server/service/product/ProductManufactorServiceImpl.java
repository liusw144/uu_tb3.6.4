package org.thingsboard.server.service.product;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.thingsboard.server.common.data.StringUtils;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.common.data.product.Product;
import org.thingsboard.server.common.data.product.ProductInfo;
import org.thingsboard.server.common.data.product.ProductManufactor;
import org.thingsboard.server.dao.DaoUtil;
import org.thingsboard.server.dao.product.ProductManufactorService;
import org.thingsboard.server.dao.product.ProductService;
import org.thingsboard.server.dao.sql.product.ProductManufactorRepository;
import org.thingsboard.server.dao.sql.product.ProductRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;


@Service
@Slf4j
@RequiredArgsConstructor
public class ProductManufactorServiceImpl implements ProductManufactorService {

    private final ProductManufactorRepository productManufactorRepository;

    @Override
    public ProductManufactor addOne(ProductManufactor productManufactor) {
        productManufactor.setProdManufactorId(IdUtil.getSnowflakeNextId());
        productManufactor.setCreatedTime(DateUtil.current());
        return productManufactorRepository.save(productManufactor);
    }

    @Override
    public ProductManufactor findOne(Long prodManufactorId) {
        return productManufactorRepository.findById(prodManufactorId).get();
    }

    @Override
    public PageData<ProductManufactor> findAll(PageLink pageLink) {
        return DaoUtil.pageToPageData(productManufactorRepository.findAll(DaoUtil.toPageable(pageLink)));
    }


    @Override
    public ProductManufactor modifyProductManufactor(ProductManufactor productManufactor) {
        ProductManufactor productManufactorOld = productManufactorRepository.findById(productManufactor.getProdManufactorId()).get();
        productManufactorOld.setCompanyName(productManufactor.getCompanyName());
        productManufactorOld.setCompanyContact(productManufactor.getCompanyContact());
        productManufactorOld.setContactPhone(productManufactor.getContactPhone());
        productManufactorOld.setContactWechat(productManufactor.getContactWechat());
        productManufactorOld.setCompanyAddress(productManufactor.getCompanyAddress());
        productManufactorOld.setCompanyDesc(productManufactor.getCompanyDesc());
        productManufactorOld.setUpdatedTime(DateUtil.current());
        productManufactorOld.setUpdatedBy(productManufactor.getUpdatedBy());
        return productManufactorRepository.save(productManufactor);
    }

    @Override
    public PageData<ProductManufactor> findListConditionalQuery(PageLink pageLink) {
        String textSearch = pageLink.getTextSearch();
        if (StringUtils.isNotBlank(textSearch)) {
            return DaoUtil.pageToPageData(productManufactorRepository.findByCompanyContactLikeOrCompanyNameLikeOrContactPhoneLike(
                    "%" + textSearch + "%",
                    "%" + textSearch + "%",
                    "%" + textSearch + "%",
                    DaoUtil.toPageableNotUnSorted(pageLink)));
        }
        return DaoUtil.pageToPageData(productManufactorRepository.findAll(DaoUtil.toPageable(pageLink)));
    }
}



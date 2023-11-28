package org.thingsboard.server.service.product;

import cn.hutool.Hutool;
import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.map.MapUtil;
import cn.hutool.json.JSON;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.thingsboard.common.util.JacksonUtil;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.common.data.product.Product;
import org.thingsboard.server.common.data.product.ProductInfo;
import org.thingsboard.server.dao.DaoUtil;
import org.thingsboard.server.dao.product.ProductService;
import org.thingsboard.server.dao.sql.product.ProductRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


@Service
@Slf4j
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;

    @Override
    public Product addOne(Product product) {
//        Product save = productRepository.save(product);
        return productRepository.saveAndFlush(product);
    }

    @Override
    public Product findOne(Long prodId) {
        return productRepository.findById(prodId).get();
    }

    @Override
    public PageData<Product> findAll(PageLink pageLink) {
        return DaoUtil.pageToPageData(productRepository.findAll(DaoUtil.toPageable(pageLink)));
    }

    @Override
    public PageData<ProductInfo> findList(PageLink pageLink) {
        Page<ProductInfo> products = productRepository.selectList(pageLink.getTextSearch(), DaoUtil.toPageable(pageLink));
        return DaoUtil.pageToPageData(products);
    }

    @Override
    public Page<Map<String, Object>> findList1(PageLink pageLink) {
        Page<Map<String, Object>> products = productRepository.selectList1(pageLink.getTextSearch(), DaoUtil.toPageable(pageLink));

        List<Map<String, Object>> content = products.getContent();
        log.info("【List content:{}】",JSONUtil.toJsonStr(content));
        List<ProductInfo> list = new ArrayList<>();
        for (Map<String, Object> stringObjectMap : content) {
            ProductInfo productInfo = BeanUtil.mapToBean(stringObjectMap, ProductInfo.class, true);
            list.add(productInfo);
        }
        log.info("【List content parse:{}】", JSONUtil.toJsonStr(list));

        return products;
    }

    @Override
    public Product modifyProduct(Product product) {
//        int update = productRepository.updateProductByMap(BeanUtil.beanToMap(product, false, true));
        int update = productRepository.updateProductByProdId(
                product.getProdName(), product.getProdCompany(), product.getProdModel(), product.getProdKind(), product.getProdType(),
                product.getNetType(), product.getNetConnectType(), product.getTransportProtocol(), product.getProdDesc(),
                product.getProdPic(), product.getUpdatedBy(), product.getUpdatedTime(), product.getPublishStaus(), product.getCertWay(),
                product.getRemark(), product.getProdId());
        if (update > 0) {
            return productRepository.findById(product.getProdId()).get();
        }
        return null;
    }

    @Override
    public Product ModifyByDynamic(Product product) {
        Product product1 = productRepository.findById(product.getProdId()).get();
        product1.setUpdatedBy(product.getUpdatedBy());
        product1.setUpdatedTime(product.getUpdatedTime());
        product1.setProdName(product.getProdName());
        return productRepository.save(product1);
    }

    @Override
    public Product saveOrUpdate(Product product) {
        return productRepository.save(product);
    }

    @Override
    public PageData<ProductInfo> findList2(PageLink pageLink) {
        Page<ProductInfo> products = productRepository.selectList2(pageLink.getTextSearch(), DaoUtil.toPageable(pageLink));
        return DaoUtil.pageToPageData(products);
    }
    @Override
    public PageData<ProductInfo> findList4(PageLink pageLink) {
        Page<ProductInfo> products = productRepository.selectList4(pageLink.getTextSearch(), DaoUtil.toPageable(pageLink));
        return DaoUtil.pageToPageData(products);
    }

}

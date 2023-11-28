package org.thingsboard.server.service.product;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.thingsboard.server.common.data.StringUtils;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.common.data.product.Product;
import org.thingsboard.server.common.data.product.ProductInfo;
import org.thingsboard.server.common.data.product.ProductKind;
import org.thingsboard.server.dao.DaoUtil;
import org.thingsboard.server.dao.product.ProductKindService;
import org.thingsboard.server.dao.sql.product.ProductKindRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;


@Service
@Slf4j
@RequiredArgsConstructor
public class ProductKindServiceImpl implements ProductKindService {

    private final ProductKindRepository productKindRepository;

    @Override
    public ProductKind addOne(ProductKind productKind) {
        //新增同级 新增子级
        if (ObjectUtil.isNull(productKind.getProdKindId())) {
            productKind.setProdKindId(IdUtil.getSnowflakeNextId());
            productKind.setCreatedTime(DateUtil.current());
            return productKindRepository.save(productKind);

        }
        ProductKind productKindNew = this.findOne(productKind.getProdKindId());
        productKindNew.setKindIdx(productKind.getKindIdx());
        productKindNew.setKindName(productKind.getKindName());
        productKindNew.setUpdatedBy(productKind.getCreatedBy());
        productKindNew.setUpdatedTime(DateUtil.current());
        return productKindRepository.save(productKindNew);
    }

    @Override
    public List<ProductKind> saveList(List<ProductKind> productKindList) {
        log.info("【ProductKindServiceImpl saveList() methods param:{} 】", JSONUtil.toJsonStr(productKindList));
        if (CollectionUtil.isNotEmpty(productKindList)) {
            ProductKind productKind = null;
            for (int i = 0; i < productKindList.size(); i++) {
                productKind = productKindList.get(i);
                Long prodKindId = productKind.getProdKindId();
                if (ObjectUtil.isNull(productKindList)) {
                    productKind.setKindIdx(i);
                    this.addOne(productKind);
                } else {
                    ProductKind productKind1 = this.findOne(productKind.getProdKindId());
                    productKind1.setKindIdx(i);
                    productKindRepository.save(productKind1);
                }
            }
            List<ProductKind> list = this.findProductKind(productKind.getFatherKind(), productKind.getRootLevel());
            log.info("【ProductKindServiceImpl saveList() methods results:{} 】", JSONUtil.toJsonStr(list));
            return list;
        }
        return null;
    }

    @Override
    public ProductKind findOne(Long prodKindId) {
        return productKindRepository.findById(prodKindId).get();
    }

    @Override
    public List<ProductKind> findProductKind(String fatherKind, Integer rootLevel) {
        return productKindRepository.findByFatherKindAndRootLevelOrderByKindIdxAsc(fatherKind, rootLevel);
    }

    @Override
    @Transactional
    public void deleteOne(Long prodKindId) {
        try {
            productKindRepository.deleteById(prodKindId);//删除自己
            productKindRepository.deleteByFatherKind(prodKindId + "");//删除子级
        } catch (Exception e) {
            log.error("delete failed,the caused reason：{}", e.getMessage());
        }
    }

    @Override
    public PageData<ProductKind> findList(Integer rootLevel, PageLink pageLink) {
        String textSearch = pageLink.getTextSearch();
        if (StringUtils.isNotBlank(textSearch)) {
            return DaoUtil.pageToPageData(productKindRepository.findByRootLevelAndKindNameLike(rootLevel, "%" + textSearch + "%", DaoUtil.toPageable(pageLink)));
        }
        return DaoUtil.pageToPageData(productKindRepository.findByRootLevel(rootLevel == null ? 0 : rootLevel, DaoUtil.toPageable(pageLink)));
    }
}

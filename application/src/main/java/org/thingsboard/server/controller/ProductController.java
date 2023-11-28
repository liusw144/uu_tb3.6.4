package org.thingsboard.server.controller;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.IdUtil;
import io.swagger.annotations.ApiOperation;
import io.swagger.annotations.ApiParam;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.thingsboard.server.common.data.exception.ThingsboardException;
import org.thingsboard.server.common.data.page.PageData;
import org.thingsboard.server.common.data.page.PageLink;
import org.thingsboard.server.common.data.product.Product;
import org.thingsboard.server.common.data.product.ProductInfo;
import org.thingsboard.server.queue.util.TbCoreComponent;

import java.util.Map;

@RestController
@TbCoreComponent
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
public class ProductController extends BaseController {

//    @RequestParam用于接收url地址传参或表单传参
//    @RequestBody用于接收json数据
//    @PathVariable用于接收路径参数，使用参数名称{}描述路径参数

    @ApiOperation(value = "查看产品详情", notes = "根据主键id查找", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyAuthority('TENANT_ADMIN', 'CUSTOMER_USER')")
//    @PreAuthorize("hasAuthority('CUSTOMER_USER')")
    @RequestMapping(value = "/product/findOne/{prodId}", method = RequestMethod.POST)
    @ResponseBody
    public Product findOne(@ApiParam(value = "产品id") @PathVariable("prodId") String prodId) throws Exception {
        checkParameter("prodId", prodId);
        return productService.findOne(Long.valueOf(prodId));
    }

    @ApiOperation(value = "新增产品", notes = "添加一个产品信息", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyAuthority('TENANT_ADMIN', 'CUSTOMER_USER')")
    @RequestMapping(value = "/product/saveProduct", method = RequestMethod.POST)//表单
    @ResponseBody
    public Product saveProduct(@ApiParam(value = "A JSON value representing the product.") @RequestBody Product product) throws Exception {
        log.info("【请求参数 product :{}】", product);
        product.setTenantId(getTenantId().getId());
        product.setCustomerId(getCurrentUser().getCustomerId().getId());
        product.setCreatedBy(getCurrentUser().getCustomerId().getId() + "");
        product.setCreatedTime(DateUtil.current());
        product.setProdId(IdUtil.getSnowflakeNextId());
        log.info("【请求拼接参数 product------ :{}】", product);
        return productService.addOne(product);
    }

    @ApiOperation(value = "分页查找",
            notes = "根据条件分页查找", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('TENANT_ADMIN')")
    @RequestMapping(value = "/product/findAll", method = RequestMethod.POST)
    @ResponseBody
    public PageData<Product> findAll(
            @ApiParam(value = "页数")
            @RequestParam int pageSize,
            @ApiParam(value = "页码")
            @RequestParam int page,
            @ApiParam(value = "模糊查询")
            @RequestParam(required = false) String textSearch,
            @ApiParam(value = "排序字段", allowableValues = "prodId,createdTime")
            @RequestParam(required = false) String sortProperty,
            @ApiParam(value = "排序顺序", allowableValues = "ASC,DESC")
            @RequestParam(required = false) String sortOrder) throws ThingsboardException {
        PageLink pageLink = createPageLink(pageSize, page, textSearch, sortProperty, sortOrder);
        return checkNotNull(productService.findAll(pageLink));
    }

    @ApiOperation(value = "分页查找",
            notes = "根据条件分页查找", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('TENANT_ADMIN')")
    @RequestMapping(value = "/product/findList", method = RequestMethod.POST)
    @ResponseBody
    public PageData<ProductInfo> findList(
            @ApiParam(value = "页数")
            @RequestParam int pageSize,
            @ApiParam(value = "页码")
            @RequestParam int page,
            @ApiParam(value = "模糊查询")
            @RequestParam(required = false) String textSearch,
            @ApiParam(value = "排序字段", allowableValues = "prodId,createdTime")
            @RequestParam(required = false) String sortProperty,
            @ApiParam(value = "排序顺序", allowableValues = "ASC,DESC")
            @RequestParam(required = false) String sortOrder) throws ThingsboardException {
        PageLink pageLink = createPageLink(pageSize, page, textSearch, sortProperty, sortOrder);
        return checkNotNull(productService.findList(pageLink));
    }

    @ApiOperation(value = "分页查找",
            notes = "根据条件分页查找", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('TENANT_ADMIN')")
    @RequestMapping(value = "/product/findList1", method = RequestMethod.POST)
    @ResponseBody
    public Page<Map<String, Object>> findList1(
            @ApiParam(value = "页数")
            @RequestParam int pageSize,
            @ApiParam(value = "页码")
            @RequestParam int page,
            @ApiParam(value = "模糊查询")
            @RequestParam(required = false) String textSearch,
            @ApiParam(value = "排序字段", allowableValues = "prod_id,created_time")
            @RequestParam(required = false) String sortProperty,
            @ApiParam(value = "排序顺序", allowableValues = "ASC,DESC")
            @RequestParam(required = false) String sortOrder) throws ThingsboardException {
        PageLink pageLink = createPageLink(pageSize, page, textSearch, sortProperty, sortOrder);
        return checkNotNull(productService.findList1(pageLink));
    }

    @ApiOperation(value = "分页查找",
            notes = "根据条件分页查找", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('TENANT_ADMIN')")
    @RequestMapping(value = "/product/findList2", method = RequestMethod.POST)
    @ResponseBody
    public PageData<ProductInfo> findList2(
            @ApiParam(value = "页数")
            @RequestParam int pageSize,
            @ApiParam(value = "页码")
            @RequestParam int page,
            @ApiParam(value = "模糊查询")
            @RequestParam(required = false) String textSearch,
            @ApiParam(value = "排序字段", allowableValues = "prod_id,created_time")
            @RequestParam(required = false) String sortProperty,
            @ApiParam(value = "排序顺序", allowableValues = "ASC,DESC")
            @RequestParam(required = false) String sortOrder) throws ThingsboardException {
        PageLink pageLink = createPageLink(pageSize, page, textSearch, sortProperty, sortOrder);
        return checkNotNull(productService.findList2(pageLink));
    }

    @ApiOperation(value = "分页查找",
            notes = "根据条件分页查找", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('TENANT_ADMIN')")
    @RequestMapping(value = "/product/findList4", method = RequestMethod.POST)
    @ResponseBody
    public PageData<ProductInfo> findList4(
            @ApiParam(value = "页数")
            @RequestParam int pageSize,
            @ApiParam(value = "页码")
            @RequestParam int page,
            @ApiParam(value = "模糊查询")
            @RequestParam(required = false) String textSearch,
            @ApiParam(value = "排序字段", allowableValues = "prodId,createdTime")
            @RequestParam(required = false) String sortProperty,
            @ApiParam(value = "排序顺序", allowableValues = "ASC,DESC")
            @RequestParam(required = false) String sortOrder) throws ThingsboardException {
        PageLink pageLink = createPageLink(pageSize, page, textSearch, sortProperty, sortOrder);
        return checkNotNull(productService.findList4(pageLink));
    }

    @ApiOperation(value = "产品信息修改",
            notes = "根据产品id修改产品信息", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('TENANT_ADMIN')")
    @RequestMapping(value = "/product/modify", method = RequestMethod.POST)
    @ResponseBody
    public Product modifyProduct(@ApiParam(value = "产品信息对象") @RequestBody Product product) throws ThingsboardException {
        checkParameter("prodId", product.getProdId() + "");
        product.setUpdatedBy(getCustomerId().getId() + "");
        product.setUpdatedTime(DateUtil.current());
        return productService.modifyProduct(product);
    }

    @ApiOperation(value = "修改",
            notes = "根据产品id更新产品", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('TENANT_ADMIN')")
    @RequestMapping(value = "/product/edit", method = RequestMethod.POST)
    @ResponseBody
    public Product saveOrUpdate(@ApiParam(value = "产品信息对象") @RequestBody Product product) throws ThingsboardException {
        checkParameter("prodId", product.getProdId() + "");
        product.setUpdatedBy(getCustomerId().getId() + "");
        product.setUpdatedTime(DateUtil.current());
        return productService.saveOrUpdate(product);
    }

    @ApiOperation(value = "修改",
            notes = "根据产品id更新产品", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAuthority('TENANT_ADMIN')")
    @RequestMapping(value = "/product/dynamic", method = RequestMethod.POST)
    @ResponseBody
    public Product ModifyByDynamic(@ApiParam(value = "产品信息对象") @RequestBody Product product) throws ThingsboardException {
        checkParameter("prodId", product.getProdId() + "");
        product.setUpdatedBy(getCustomerId().getId() + "");
        product.setUpdatedTime(DateUtil.current());
//        ProductInfo productInfo = new ProductInfo(3L,new Product(product));
        ProductInfo productInfo1 = new ProductInfo();
        return productService.ModifyByDynamic(product);
    }
}


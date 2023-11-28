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
import org.thingsboard.server.common.data.product.ProductManufactor;
import org.thingsboard.server.queue.util.TbCoreComponent;

import java.util.Map;

@RestController
@TbCoreComponent
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
public class ProductManufactorController extends BaseController {

//    @RequestParam用于接收url地址传参或表单传参
//    @RequestBody用于接收json数据
//    @PathVariable用于接收路径参数，使用参数名称{}描述路径参数

    @ApiOperation(value = "查看产品厂家详情", notes = "根据主键id查看产品厂家详情", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyAuthority('TENANT_ADMIN', 'CUSTOMER_USER')")
    @RequestMapping(value = "/prodManufactor/findOne/{prodManufactorId}", method = RequestMethod.POST)
    @ResponseBody
    public ProductManufactor findOne(@ApiParam(value = "产品厂家id") @PathVariable("prodManufactorId") String prodManufactorId) throws ThingsboardException {
        checkParameter("prodManufactorId", prodManufactorId);
        return productManufactorService.findOne(Long.valueOf(prodManufactorId));
    }

    @ApiOperation(value = "新增产品厂家信息", notes = "添加一个产品厂家信息", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyAuthority('TENANT_ADMIN', 'CUSTOMER_USER')")
    @RequestMapping(value = "/prodManufactor/saveManufactor", method = RequestMethod.POST)
    @ResponseBody
    public ProductManufactor saveProduct(@ApiParam(value = "厂家信息bean.") @RequestBody ProductManufactor productManufactor) throws ThingsboardException {
        log.info("【req params productManufactor :{}】", productManufactor);
        productManufactor.setCreatedBy(getCurrentUser().getCustomerId().getId() + "");
        return productManufactorService.addOne(productManufactor);
    }

//    @ApiOperation(value = "分页查找", notes = "根据条件分页查找", produces = MediaType.APPLICATION_JSON_VALUE)
//    @PreAuthorize("hasAnyAuthority('TENANT_ADMIN', 'CUSTOMER_USER')")
//    @RequestMapping(value = "/productManufactor/findAll", method = RequestMethod.POST)
//    @ResponseBody
//    public PageData<ProductManufactor> findAll(
//            @ApiParam(value = "页数")
//            @RequestParam int pageSize,
//            @ApiParam(value = "页码")
//            @RequestParam int page,
//            @ApiParam(value = "模糊查询")
//            @RequestParam(required = false) String textSearch,
//            @ApiParam(value = "排序字段", allowableValues = "prodManufactorId,createdTime")
//            @RequestParam(required = false) String sortProperty,
//            @ApiParam(value = "排序顺序", allowableValues = "ASC,DESC")
//            @RequestParam(required = false) String sortOrder) throws ThingsboardException {
//        PageLink pageLink = createPageLink(pageSize, page, textSearch, sortProperty, sortOrder);
//        return checkNotNull(productManufactorService.findAll(pageLink));
//    }


    @ApiOperation(value = "分页查找", notes = "根据条件分页查找", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyAuthority('TENANT_ADMIN', 'CUSTOMER_USER')")
    @RequestMapping(value = "/prodManufactor/conditionalQuery", method = RequestMethod.POST)
    @ResponseBody
    public PageData<ProductManufactor> findListConditionalQuery(
            @ApiParam(value = "页数")
            @RequestParam int pageSize,
            @ApiParam(value = "页码")
            @RequestParam int page,
            @ApiParam(value = "模糊查询")
            @RequestParam(required = false) String textSearch,
            @ApiParam(value = "排序字段", allowableValues = "prodManufactorId,createdTime")
            @RequestParam(required = false, defaultValue = "prodManufactorId") String sortProperty,
            @ApiParam(value = "排序顺序", allowableValues = "ASC,DESC")
            @RequestParam(required = false, defaultValue = "ASC") String sortOrder) throws ThingsboardException {
        PageLink pageLink = createPageLink(pageSize, page, textSearch, sortProperty, sortOrder);
        return checkNotNull(productManufactorService.findListConditionalQuery(pageLink));
    }


    @ApiOperation(value = "修改厂家信息", notes = "根据产品id更新产品厂家信息", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyAuthority('TENANT_ADMIN', 'CUSTOMER_USER')")
    @RequestMapping(value = "/productManufactor/edit", method = RequestMethod.POST)
    @ResponseBody
    public ProductManufactor modifyProductManufactor(@ApiParam(value = "厂家信息bean") @RequestBody ProductManufactor productManufactor) throws ThingsboardException {
        checkParameter("prodId", productManufactor.getProdManufactorId() + "");
        productManufactor.setUpdatedBy(getCustomerId().getId() + "");
        return productManufactorService.modifyProductManufactor(productManufactor);
    }

}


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
import org.thingsboard.server.common.data.product.ProductKind;
import org.thingsboard.server.queue.util.TbCoreComponent;

import java.util.List;
import java.util.Map;

@RestController
@TbCoreComponent
@RequestMapping("/api")
@RequiredArgsConstructor
@Slf4j
public class ProductKindController extends BaseController {

//    @RequestParam用于接收url地址传参或表单传参
//    @RequestBody用于接收json数据
//    @PathVariable用于接收路径参数，使用参数名称{}描述路径参数

    @ApiOperation(value = "新增产品分类", notes = "添加一个产品信息分类", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyAuthority('TENANT_ADMIN', 'CUSTOMER_USER')")
    @RequestMapping(value = "/productKind/addOneOrEdit", method = RequestMethod.POST)
    @ResponseBody
    public ProductKind saveProductKind(@ApiParam(value = "产品分类bean") @RequestBody ProductKind productKind) throws Exception {
        log.info("【请求参数 productKind :{}】", productKind);
        productKind.setCreatedBy(getCurrentUser().getCustomerId() + "");
        log.info("【请求拼接参数 product------ :{}】", productKind);
        return productKindService.addOne(productKind);
    }

    @ApiOperation(value = "删除产品分类", notes = "删除一个产品信息分类以及子分类", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyAuthority('TENANT_ADMIN', 'CUSTOMER_USER')")
    @RequestMapping(value = "/productKind/delete/{productKindId}", method = RequestMethod.POST)
    @ResponseBody
    public void deleteProductKind(@ApiParam(value = "层级id") @PathVariable String productKindId) throws ThingsboardException {
        log.info("【请求参数 productKindId :{}】", productKindId);
        checkParameter("productKindId", productKindId);
        productKindService.deleteOne(Long.valueOf(productKindId));
    }


    @ApiOperation(value = "查看产品分类", notes = "查看产品分类分类以及子分类", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyAuthority('TENANT_ADMIN', 'CUSTOMER_USER')")
    @RequestMapping(value = "/productKind/findProductKind/{fatherKind}/{rootLevel}", method = RequestMethod.POST)
    @ResponseBody
    public List<ProductKind> findProductKind(@ApiParam(value = "父级id") @PathVariable String fatherKind, @ApiParam(value = "层级") @PathVariable Integer rootLevel) throws ThingsboardException {
        log.info("【req params fatherKind :{}，rootLevel：{}】", fatherKind, rootLevel);
        checkParameter("fatherKind", fatherKind);
        checkParameter("rootLevel", rootLevel + "");
        return productKindService.findProductKind(fatherKind, rootLevel);
    }

    @ApiOperation(value = "分页查看产品分类列表", notes = "分页查看产品分类列表", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyAuthority('TENANT_ADMIN', 'CUSTOMER_USER')")
    @RequestMapping(value = "/productKind/findList", method = RequestMethod.POST)
    @ResponseBody
    public PageData<ProductKind> findList(
            @ApiParam(value = "分类层级")
            @RequestParam(defaultValue = "0") Integer rootLevel,
            @ApiParam(value = "页数")
            @RequestParam int pageSize,
            @ApiParam(value = "页码")
            @RequestParam int page,
            @ApiParam(value = "模糊查询")
            @RequestParam(required = false, defaultValue = "") String textSearch,
            @ApiParam(value = "排序字段", allowableValues = "kindIdx,prodKindId,createdTime")
            @RequestParam(required = false, defaultValue = "kindIdx") String sortProperty,
            @ApiParam(value = "排序顺序", allowableValues = "ASC,DESC")
            @RequestParam(required = false, defaultValue = "ASC") String sortOrder) throws ThingsboardException {
        PageLink pageLink = createPageLink(pageSize, page, textSearch, sortProperty, sortOrder);
        return checkNotNull(productKindService.findList(rootLevel, pageLink));
    }
}


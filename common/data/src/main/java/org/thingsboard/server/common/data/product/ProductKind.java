package org.thingsboard.server.common.data.product;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.annotations.ApiModel;
import lombok.Data;
import org.hibernate.annotations.DynamicUpdate;
import org.thingsboard.server.common.data.TimestampConvert;

import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

@ApiModel
@Data
@Entity
@Table(name = "yys_product_kind")
@DynamicUpdate(value = true)
public class ProductKind {

    @Id
    @JsonSerialize(using = ToStringSerializer.class)
    private Long prodKindId;
    private String kindName;
    private Integer rootLevel;//0表示root 1表示下一级 2表示1的下一级
    private String fatherKind;// 父级prodKindId
    private Integer kindIdx;//排序标识
    private String updatedBy;
    @Convert(converter = TimestampConvert.class)
    private Long updatedTime;
    private String createdBy;
    @Convert(converter = TimestampConvert.class)
    private Long createdTime;
    private String remark;


}

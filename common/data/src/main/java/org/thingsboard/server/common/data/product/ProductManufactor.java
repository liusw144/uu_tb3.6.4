package org.thingsboard.server.common.data.product;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.annotations.ApiModel;
import lombok.Data;
import org.hibernate.annotations.DynamicUpdate;
import org.springframework.format.annotation.DateTimeFormat;
import org.thingsboard.server.common.data.TimestampConvert;

import javax.persistence.*;
import java.util.Date;

@ApiModel
@Data
@Entity
@Table(name = "yys_product_manufactor")
@DynamicUpdate
public class ProductManufactor {
    @Id
    @JsonSerialize(using = ToStringSerializer.class)
    private Long prodManufactorId;
    private String companyName;
    private String companyAddress;
    private String companyContact;
    private String contactPhone;
    private String contactWechat;
    private String companyDesc;
    private String updatedBy;
//    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")//后台到前台
//    @DateTimeFormat(pattern = "yyyy-MM-dd")//前台到后台
    @Convert(converter = TimestampConvert.class)
    private Long updatedTime;
    private String createdBy;
    @Convert(converter = TimestampConvert.class)
    private Long createdTime;
    private String remark;
}

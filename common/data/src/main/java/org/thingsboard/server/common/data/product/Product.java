package org.thingsboard.server.common.data.product;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import io.swagger.annotations.ApiModel;
import lombok.Data;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Type;
import org.thingsboard.server.common.data.TimestampConvert;


import javax.persistence.*;
import java.io.Serializable;
import java.util.UUID;

@ApiModel
@Data
@Entity
@Table(name = "yys_product")
@DynamicUpdate(value = true)
public class Product implements Serializable {
    @Id
//    @GeneratedValue(strategy = GenerationType.AUTO)
    @JsonSerialize(using = ToStringSerializer.class)
//    @Column(name = "prod_id")
    private Long prodId;
    private String prodName;
    private String prodCompany;
    private String prodModel;
    private String prodKind;
    private String prodType;
    private String netType;
    private String netConnectType;
    private String transportProtocol;
    private String prodDesc;
    private String prodPic;
    private String createdBy;
    //    @Temporal(TemporalType.TIMESTAMP)
    @Convert(converter = TimestampConvert.class)
    private Long createdTime;
    private String updatedBy;
    /**
     * @Temporal注释有三个可选的值： TemporalType.DATE：表示只保留日期部分，忽略时间部分。
     * TemporalType.TIME：表示只保留时间部分，忽略日期部分。
     * TemporalType.TIMESTAMP：表示同时保留日期和时间。
     */
//    @Temporal(TemporalType.TIMESTAMP)
    @Convert(converter = TimestampConvert.class)
    private Long updatedTime;
    private String publishStaus;
    private String certWay;
    private String remark;
    @Type(type = "uuid-char")
    private UUID customerId;
    @Type(type = "uuid-char")
    private UUID tenantId;
//
//    @Column(insertable = false,updatable = false)
//    private Integer prodNum;

}

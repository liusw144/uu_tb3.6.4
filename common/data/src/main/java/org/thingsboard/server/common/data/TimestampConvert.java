package org.thingsboard.server.common.data;


import lombok.extern.slf4j.Slf4j;

import javax.persistence.AttributeConverter;
import javax.persistence.Convert;
import javax.persistence.Converter;
import java.sql.Timestamp;


@Converter
@Slf4j
public class TimestampConvert implements AttributeConverter<Long, Timestamp> {
//    @Override
//    public Date convertToDatabaseColumn(Long attribute) {
//        return new Date(attribute);
//    }
//
//    @Override
//    public Long convertToEntityAttribute(Date dbData) {
//        return dbData.getTime();
//    }

//        @Override
//        public Date convertToDatabaseColumn(Long millis) {
//            retrun new Date(millis);
//        }
//
//        @Override
//        public Long convertToEntityAttribute(Date date) {
//            return date.getTime();
//        }


    @Override
    public Timestamp convertToDatabaseColumn(Long attribute) {
        log.info("【convertToDatabaseColumn 转换前时间：{}】",attribute);
        log.info("【convertToDatabaseColumn 转换后时间：{}】",attribute==null?null:new Timestamp(attribute));
        return attribute==null?null:new Timestamp(attribute);
    }

    @Override
    public Long convertToEntityAttribute(Timestamp dbData) {
        log.info("【convertToEntityAttribute 转换前时间：{}】",dbData);
        log.info("【convertToEntityAttribute 转换后时间：{}】",dbData==null? null: dbData.getTime());
//        log.info("【convertToEntityAttribute 转换后时间：{}】",dbData.getTime());
        return dbData==null? null: dbData.getTime();
    }
}

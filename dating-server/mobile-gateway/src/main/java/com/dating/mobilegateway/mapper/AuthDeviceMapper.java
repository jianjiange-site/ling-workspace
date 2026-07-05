package com.dating.mobilegateway.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dating.mobilegateway.entity.AuthDevice;
import org.apache.ibatis.annotations.Mapper;

/** 鉴权域单表 CRUD（红线 1：禁 JOIN，组装在 service 层）。 */
@Mapper
public interface AuthDeviceMapper extends BaseMapper<AuthDevice> {
}

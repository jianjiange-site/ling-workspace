package com.dating.mobilegateway.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.dating.mobilegateway.entity.AuthRefreshToken;
import org.apache.ibatis.annotations.Mapper;

/** 鉴权域单表 CRUD（红线 1：禁 JOIN）。 */
@Mapper
public interface AuthRefreshTokenMapper extends BaseMapper<AuthRefreshToken> {
}

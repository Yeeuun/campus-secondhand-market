package com.campusmarket.common.config;

import com.campusmarket.common.BusinessException;
import com.campusmarket.m06review.service.ImagePort;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.autoconfigure.AutoConfiguration;

@AutoConfiguration
public class ImageConfiguration {
    @Bean @ConditionalOnMissingBean(ImagePort.class)
    ImagePort imagePort(org.springframework.core.env.Environment env,org.springframework.jdbc.core.JdbcTemplate jdbc) {
        boolean demo=env.acceptsProfiles(org.springframework.core.env.Profiles.of("demo","d-test"));
        return (owner,urls)-> {
            if(!demo) throw new BusinessException(503,"UPLOAD_ADAPTER_REQUIRED","尚未接入共享上传凭据校验，请联系开发人员");
            for(String url:urls) if(jdbc.queryForObject("SELECT COUNT(*) FROM demo_upload WHERE url=? AND owner_id=? AND `usage`='review'",Integer.class,url,owner)!=1)
                throw new BusinessException(400,"INVALID_IMAGE","返图不存在、用途不符或不属于当前用户");
        };
    }
}

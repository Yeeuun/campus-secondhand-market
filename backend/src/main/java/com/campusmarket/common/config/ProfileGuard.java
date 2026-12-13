package com.campusmarket.common.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

class ProfileGuard implements InitializingBean {
    private final Environment env;
    ProfileGuard(Environment env) {this.env=env;}
    @Override public void afterPropertiesSet() {
        if(env.acceptsProfiles(Profiles.of("demo")) && env.acceptsProfiles(Profiles.of("integration","prod","production")))
            throw new IllegalStateException("demo cannot be enabled alongside integration/production");
    }
}

package com.ruoyi.aip.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * AIP 拦截器注册:管理端接口对候选人账号封闭
 *
 * @author ruoyi
 */
@Configuration
public class AipWebMvcConfig implements WebMvcConfigurer {

    @Autowired
    private AipManageGuardInterceptor aipManageGuardInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(aipManageGuardInterceptor)
                .addPathPatterns("/aip/manage/**");
    }
}

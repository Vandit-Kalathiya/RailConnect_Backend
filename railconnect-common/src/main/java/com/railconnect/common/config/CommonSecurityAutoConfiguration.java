package com.railconnect.common.config;

import com.railconnect.common.aspect.SecurityAuthorizationAspect;
import com.railconnect.common.feign.UserContextFeignInterceptor;
import com.railconnect.common.filter.RequestLoggingFilter;
import com.railconnect.common.filter.UserContextFilter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@AutoConfiguration
public class CommonSecurityAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(SecurityAuthorizationAspect.class)
    public SecurityAuthorizationAspect securityAuthorizationAspect() {
        return new SecurityAuthorizationAspect();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(name = "jakarta.servlet.Filter")
    public static class ServletWebSecurityConfiguration {

        @Bean
        @ConditionalOnMissingBean(UserContextFilter.class)
        public UserContextFilter userContextFilter() {
            return new UserContextFilter();
        }

        @Bean
        @ConditionalOnMissingBean(RequestLoggingFilter.class)
        public com.railconnect.common.filter.RequestLoggingFilter requestLoggingFilter() {
            return new com.railconnect.common.filter.RequestLoggingFilter();
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "feign.RequestInterceptor")
    public static class FeignSecurityConfiguration {

        @Bean
        @ConditionalOnMissingBean(UserContextFeignInterceptor.class)
        public UserContextFeignInterceptor userContextFeignInterceptor() {
            return new UserContextFeignInterceptor();
        }
    }
}

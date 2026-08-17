package com.railconnect.common.feign;

import com.railconnect.common.constant.SecurityConstants;
import com.railconnect.common.context.UserContext;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class UserContextFeignInterceptor implements RequestInterceptor {

    @Override
    public void apply(RequestTemplate template) {
        UserContext.UserAuthInfo user = UserContext.get();
        if (user != null && user.userId() != null) {
            if (!template.headers().containsKey(SecurityConstants.USER_ID_HEADER)) {
                template.header(SecurityConstants.USER_ID_HEADER, user.userId());
            }
            if (user.email() != null && !template.headers().containsKey(SecurityConstants.USER_EMAIL_HEADER)) {
                template.header(SecurityConstants.USER_EMAIL_HEADER, user.email());
            }
            List<String> roles = user.roles();
            if (roles != null && !roles.isEmpty() && !template.headers().containsKey(SecurityConstants.USER_ROLES_HEADER)) {
                template.header(SecurityConstants.USER_ROLES_HEADER, String.join(",", roles));
            }
            if (!template.headers().containsKey(SecurityConstants.MFA_VERIFIED_HEADER)) {
                template.header(SecurityConstants.MFA_VERIFIED_HEADER, String.valueOf(user.mfaVerified()));
            }
        }
    }
}

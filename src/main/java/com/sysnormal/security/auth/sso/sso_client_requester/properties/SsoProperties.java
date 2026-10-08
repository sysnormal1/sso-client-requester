package com.sysnormal.security.auth.sso.sso_client_requester.properties;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@ConfigurationProperties(prefix = "sso")
@Component
@Getter
@Setter
public class SsoProperties {
    private String baseEndpoint = "http://localhost:3001";
    private String loginEndpoint = "/auth/login";
    private String refreshTokenEndpoint = "/auth/refresh_token";
    private String defaultEmail;
    private String defaultPassword;
    private Long defaultDomainId = 1L;
}

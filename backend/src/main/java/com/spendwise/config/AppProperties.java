package com.spendwise.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Settings under "app" in application.yml. Secrets come from backend/.env or real environment variables. */
@ConfigurationProperties("app")
public record AppProperties(
        String timezone,
        String clientUrl,
        boolean secureCookies,
        String jwtAccessSecret,
        String jwtRefreshSecret,
        int accessTokenMinutes,
        int refreshTokenDays,
        int maxUploadMb,
        String uploadDir,
        String openaiApiKey,
        String openaiModel,
        boolean jobsEnabled,
        boolean rateLimitEnabled,
        String proxySecret) {
}

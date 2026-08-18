package com.issueloop.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;

/**
 * SPA 深链支持：非 /api 且未命中静态文件的路径（如 /issues/6 刷新）回退 index.html。
 * 注解控制器（/api/**）优先于资源处理器，不受影响。
 */
@Configuration
public class SpaWebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                // file: 在前：容器里前端产物在 /app/static；classpath 兜底（本仓库不打进 jar，dev 由 vite 提供）
                .addResourceLocations("file:/app/static/", "classpath:/static/")
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String resourcePath, Resource location) throws IOException {
                        Resource requested = location.createRelative(resourcePath);
                        if (requested.exists() && requested.isReadable()) {
                            return requested;
                        }
                        if (!resourcePath.startsWith("api/")) {
                            // SPA 回退：index.html 必须真实存在才返回，否则交给下一个 location
                            Resource fallback = location.createRelative("index.html");
                            return fallback.exists() && fallback.isReadable() ? fallback : null;
                        }
                        return null;
                    }
                });
    }
}

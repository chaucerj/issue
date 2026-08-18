package com.issueloop.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * SQLite JDBC 不会自建父目录：在数据源初始化前按 spring.datasource.url 创建库文件所在目录。
 * 幂等；:memory: 与无文件路径跳过。
 */
public class DataDirEnvironmentPostProcessor implements EnvironmentPostProcessor {

    private static final String PREFIX = "jdbc:sqlite:";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String url = environment.getProperty("spring.datasource.url", PREFIX + "./data/issueloop.db");
        if (url == null || !url.startsWith(PREFIX)) {
            return;
        }
        String path = url.substring(PREFIX.length());
        if (path.isBlank() || path.startsWith(":")) {
            return;
        }
        Path parent = Path.of(path).toAbsolutePath().getParent();
        if (parent == null) {
            return;
        }
        try {
            Files.createDirectories(parent);
        } catch (IOException e) {
            throw new IllegalStateException("无法创建 SQLite 数据目录: " + parent, e);
        }
    }
}

package com.issueloop;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.issueloop.mapper")
public class IssueLoopApplication {

    public static void main(String[] args) {
        SpringApplication.run(IssueLoopApplication.class, args);
    }
}

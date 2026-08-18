package com.issueloop;

import com.issueloop.entity.User;
import com.issueloop.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 底座验证：上下文启动 + schema 建表 + 空库种子 3 账号。
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:sqlite:target/test-issueloop.db")
class BootApplicationTest {

    @Autowired
    private UserMapper userMapper;

    @Test
    void contextLoadsWithSchemaAndSeededUsers() {
        List<User> users = userMapper.selectList(null);
        assertEquals(3, users.size(), "空库应种子 3 个默认账号");
    }
}

package com.issueloop;

import com.issueloop.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 种子开关：app.seed.enabled=false 时空库不种任何账号。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:target/test-noseed.db",
        "app.seed.enabled=false"
})
class SeedSwitchTest {

    @Autowired
    UserMapper userMapper;

    @Test
    void seedingDisabledLeavesEmptyUserTable() {
        // 独立空库 + 关闭种子 → 0 账号（默认开启路径由 BootApplicationTest 覆盖）
        assertEquals(0, userMapper.selectCount(null));
    }
}

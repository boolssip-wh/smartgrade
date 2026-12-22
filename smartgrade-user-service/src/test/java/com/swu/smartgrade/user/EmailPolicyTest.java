package com.swu.smartgrade.user;

import com.swu.smartgrade.common.api.BusinessException;
import com.swu.smartgrade.user.application.EmailPolicy;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EmailPolicyTest {
    @Test
    void acceptsQqMailOnly() {
        assertThat(EmailPolicy.normalize("3865327010@QQ.com")).isEqualTo("3865327010@qq.com");
        assertThat(EmailPolicy.normalize("teacher.name@qq.com")).isEqualTo("teacher.name@qq.com");
        for (String invalid : new String[]{"teacher@163.com", "teacher@gmail.com",
                "teacher@126.com", "teacher@outlook.com", "teacher@qq",
                "not-an-email", "@qq.com"}) {
            assertThatThrownBy(() -> EmailPolicy.normalize(invalid))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("请使用 QQ 邮箱绑定");
        }
    }
}

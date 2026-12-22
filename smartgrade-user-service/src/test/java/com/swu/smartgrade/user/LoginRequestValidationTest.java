package com.swu.smartgrade.user;

import com.swu.smartgrade.user.api.dto.LoginRequest;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LoginRequestValidationTest {
    @Test
    void loginTrimsAccountButDoesNotApplyRegistrationPasswordRules() {
        assertThat(new LoginRequest(" teacher1 ", "111").username()).isEqualTo("teacher1");
        assertThat(new LoginRequest("teacher1", "111").password()).isEqualTo("111");
    }
}

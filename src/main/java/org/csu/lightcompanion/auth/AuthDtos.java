package org.csu.lightcompanion.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 用户与授权模块的请求/响应 DTO。
 */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "账号不能为空") @Size(min = 3, max = 64, message = "账号长度 3-64") String account,
            @NotBlank(message = "密码不能为空") @Size(min = 6, max = 64, message = "密码长度 6-64") String password,
            String nickname) {
    }

    public record LoginRequest(
            @NotBlank(message = "账号不能为空") String account,
            @NotBlank(message = "密码不能为空") String password) {
    }

    public record LoginResponse(String token, Long userId, String nickname, boolean demo) {
    }

    /** 偏好资料更新（字段可选，缺省不覆盖） */
    public record ProfileUpdate(
            Integer availableMinutes,
            String interests,
            String socialPreference,
            String musicPreference,
            String bodyLimitations) {
    }

    public record DataSourceRequest(
            @NotBlank(message = "来源类型不能为空") String sourceType,
            String deviceName,
            Boolean authorized) {
    }
}

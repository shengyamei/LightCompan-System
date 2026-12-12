package org.csu.lightcompanion.security;

import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.audit.AuditService;
import org.csu.lightcompanion.common.ApiResponse;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

/**
 * 登录鉴权拦截器：
 * - 白名单（注册/登录/健康检查/红牌检测/红牌规则/免责声明/百科只读）免登录；
 * - 其余接口校验 Authorization: Bearer <token>，失败返回 401；
 * - 请求结束后写入接口访问审计（脱敏，仅记录方法+URI）。
 */
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    private static final Set<String> WHITELIST_PREFIX = Set.of(
            "/api/auth/login",
            "/api/auth/register",
            "/api/admin/health",
            "/api/safety/check",
            "/api/safety/rules",
            "/api/safety/disclaimer",
            "/api/knowledge"
    );

    public static final String ATTR_USER_ID = "LC_USER_ID";
    public static final String ATTR_ANONYMOUS = "LC_ANONYMOUS";

    private final JwtUtil jwtUtil;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        String uri = request.getRequestURI();
        boolean whitelisted = WHITELIST_PREFIX.stream().anyMatch(uri::startsWith);

        if (whitelisted) {
            request.setAttribute(ATTR_ANONYMOUS, true);
            return true;
        }

        String token = extractToken(request);
        Long userId = token == null ? null : jwtUtil.parse(token);
        if (userId == null) {
            response.setStatus(401);
            response.setContentType("application/json;charset=UTF-8");
            // 注意：Map.of 不接受 null 值，统一改用 ApiResponse 输出标准结构（data=null）
            response.getWriter().write(objectMapper.writeValueAsString(
                    ApiResponse.error(401, "请先登录")));
            return false;
        }
        request.setAttribute(ATTR_USER_ID, userId);
        UserContext.set(userId);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception ex) {
        Long userId = (Long) request.getAttribute(ATTR_USER_ID);
        if (userId != null) {
            auditService.log(userId, "REQUEST",
                    request.getMethod() + " " + request.getRequestURI());
        }
        UserContext.clear();
    }

    private String extractToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7).trim();
        }
        return null;
    }
}

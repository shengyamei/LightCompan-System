package org.csu.lightcompanion.auth;

import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.audit.AuditService;
import org.csu.lightcompanion.common.BizException;
import org.csu.lightcompanion.security.JwtUtil;
import org.mindrot.jbcrypt.BCrypt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 注册登录：密码 BCrypt 哈希存储，登录签发自研 JWT。
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final JwtUtil jwtUtil;
    private final AuditService auditService;

    @Transactional
    public AuthDtos.LoginResponse register(AuthDtos.RegisterRequest req) {
        if (userRepository.existsByAccount(req.account())) {
            throw new BizException("该账号已被注册");
        }
        User user = new User();
        user.setAccount(req.account());
        user.setPassword(BCrypt.hashpw(req.password(), BCrypt.gensalt()));
        user.setNickname(req.nickname() == null || req.nickname().isBlank() ? req.account() : req.nickname());
        userRepository.save(user);

        UserProfile profile = new UserProfile();
        profile.setUserId(user.getId());
        profileRepository.save(profile);

        auditService.log(user.getId(), "REGISTER", "account=" + req.account());
        String token = jwtUtil.generate(user.getId());
        return new AuthDtos.LoginResponse(token, user.getId(), user.getNickname(), Boolean.TRUE.equals(user.getIsDemo()));
    }

    public AuthDtos.LoginResponse login(AuthDtos.LoginRequest req) {
        User user = userRepository.findByAccount(req.account())
                .orElseThrow(() -> new BizException(401, "账号或密码错误"));
        if (!BCrypt.checkpw(req.password(), user.getPassword())) {
            auditService.log(user.getId(), "LOGIN_FAIL", "account=" + req.account());
            throw new BizException(401, "账号或密码错误");
        }
        String token = jwtUtil.generate(user.getId());
        auditService.log(user.getId(), "LOGIN", "account=" + req.account());
        return new AuthDtos.LoginResponse(token, user.getId(), user.getNickname(), Boolean.TRUE.equals(user.getIsDemo()));
    }
}

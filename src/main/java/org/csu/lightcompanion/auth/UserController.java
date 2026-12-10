package org.csu.lightcompanion.auth;

import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.common.BizException;
import org.csu.lightcompanion.security.UserContext;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 我的与授权：查看/更新偏好资料；查看账号信息。
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;

    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me() {
        Long userId = UserContext.require();
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BizException(404, "用户不存在"));
        return ApiResponse.ok(Map.of(
                "userId", user.getId(),
                "account", user.getAccount(),
                "nickname", user.getNickname(),
                "demo", Boolean.TRUE.equals(user.getIsDemo())));
    }

    @GetMapping("/profile")
    public ApiResponse<UserProfile> getProfile() {
        Long userId = UserContext.require();
        return ApiResponse.ok(profileRepository.findById(userId)
                .orElseGet(() -> {
                    UserProfile p = new UserProfile();
                    p.setUserId(userId);
                    return profileRepository.save(p);
                }));
    }

    @PutMapping("/profile")
    @Transactional
    public ApiResponse<UserProfile> updateProfile(@RequestBody AuthDtos.ProfileUpdate req) {
        Long userId = UserContext.require();
        UserProfile p = profileRepository.findById(userId).orElseGet(() -> {
            UserProfile np = new UserProfile();
            np.setUserId(userId);
            return np;
        });
        if (req.availableMinutes() != null) {
            p.setAvailableMinutes(req.availableMinutes());
        }
        if (req.interests() != null) {
            p.setInterests(req.interests());
        }
        if (req.socialPreference() != null) {
            p.setSocialPreference(req.socialPreference());
        }
        if (req.musicPreference() != null) {
            p.setMusicPreference(req.musicPreference());
        }
        if (req.bodyLimitations() != null) {
            p.setBodyLimitations(req.bodyLimitations());
        }
        return ApiResponse.ok(profileRepository.save(p));
    }
}

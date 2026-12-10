package org.csu.lightcompanion.auth;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.audit.AuditService;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.common.BizException;
import org.csu.lightcompanion.security.UserContext;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 数据源授权管理：登记设备、查看列表、开关授权（可随时撤回）。
 */
@RestController
@RequestMapping("/api/datasources")
@RequiredArgsConstructor
public class DataSourceController {

    private final DataSourceAuthRepository repository;
    private final AuditService auditService;

    @GetMapping
    public ApiResponse<List<DataSourceAuth>> list() {
        return ApiResponse.ok(repository.findByUserIdOrderByIdAsc(UserContext.require()));
    }

    @PostMapping
    @Transactional
    public ApiResponse<DataSourceAuth> register(@Valid @RequestBody AuthDtos.DataSourceRequest req) {
        Long userId = UserContext.require();
        if (repository.existsByUserIdAndSourceType(userId, req.sourceType())) {
            throw new BizException("该来源类型已登记，请直接修改授权状态");
        }
        DataSourceAuth ds = new DataSourceAuth();
        ds.setUserId(userId);
        ds.setSourceType(req.sourceType());
        ds.setDeviceName(req.deviceName() == null ? "" : req.deviceName());
        ds.setAuthorized(req.authorized() == null || req.authorized());
        repository.save(ds);
        auditService.log(userId, "AUTHORIZE", "source=" + req.sourceType());
        return ApiResponse.ok(ds);
    }

    /** 开关授权：撤回后不影响本地规则模式 */
    @PutMapping("/{id}")
    @Transactional
    public ApiResponse<DataSourceAuth> update(@PathVariable Long id,
                                              @Valid @RequestBody AuthDtos.DataSourceRequest req) {
        Long userId = UserContext.require();
        DataSourceAuth ds = repository.findById(id)
                .filter(d -> d.getUserId().equals(userId))
                .orElseThrow(() -> new BizException(404, "数据源不存在"));
        if (req.authorized() != null) {
            ds.setAuthorized(req.authorized());
        }
        if (req.deviceName() != null) {
            ds.setDeviceName(req.deviceName());
        }
        if (Boolean.TRUE.equals(req.authorized())) {
            ds.setLastSyncAt(LocalDateTime.now());
        }
        repository.save(ds);
        auditService.log(userId, "AUTHORIZE", "source=" + ds.getSourceType() + ", authorized=" + ds.getAuthorized());
        return ApiResponse.ok(ds);
    }
}

package org.csu.lightcompanion.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DataSourceAuthRepository extends JpaRepository<DataSourceAuth, Long> {

    List<DataSourceAuth> findByUserIdOrderByIdAsc(Long userId);

    boolean existsByUserIdAndSourceType(Long userId, String sourceType);
}

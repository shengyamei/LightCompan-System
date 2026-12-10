package org.csu.lightcompanion.interest;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InterestTryRepository extends JpaRepository<InterestTry, Long> {

    List<InterestTry> findTop50ByUserIdOrderByIdDesc(Long userId);

    void deleteByUserId(Long userId);
}

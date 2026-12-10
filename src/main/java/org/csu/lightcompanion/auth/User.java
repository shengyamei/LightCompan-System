package org.csu.lightcompanion.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 用户表：账号、BCrypt 密码哈希、昵称、演示隔离标记。
 */
@Getter
@Setter
@Entity
@Table(name = "user")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 账号（唯一） */
    @Column(nullable = false, unique = true, length = 64)
    private String account;

    /** 密码（BCrypt 哈希，绝不明文落库） */
    @Column(nullable = false, length = 100)
    private String password;

    @Column(nullable = false, length = 64)
    private String nickname = "";

    /** 演示账号标记：1=演示数据物理隔离，不进入真实统计 */
    @Column(nullable = false)
    private Boolean isDemo = false;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}

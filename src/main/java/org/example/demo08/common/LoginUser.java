package org.example.demo08.common;

/**
 * 当前登录用户的轻量身份快照（存入 TokenStore / Redis 与 ThreadLocal UserContext）。
 */
public class LoginUser {
    private Long userId;
    private String username;
    private String role;

    public LoginUser() {
    }

    public LoginUser(Long userId, String username, String role) {
        this.userId = userId;
        this.username = username;
        this.role = role;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }
}

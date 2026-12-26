package org.example.demo08.vo;

/**
 * GET /api/auth/me 接口出参 VO（刷新页面恢复权威身份，绝不返回 password）。
 */
public class UserProfileVO {
    private Long userId;
    private String username;
    private String role;

    public UserProfileVO() {
    }

    public UserProfileVO(Long userId, String username, String role) {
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

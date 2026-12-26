package org.example.demo08.vo;

/**
 * 登录 / 注册接口统一出参 VO（脱敏，绝不返回 password）。
 */
public class LoginVO {
    private String token;
    private Long userId;
    private String username;
    private String role;

    public LoginVO() {
    }

    public LoginVO(String token, Long userId, String username, String role) {
        this.token = token;
        this.userId = userId;
        this.username = username;
        this.role = role;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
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

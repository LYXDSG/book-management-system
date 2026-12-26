package org.example.demo08.controller;

import org.example.demo08.common.LoginUser;
import org.example.demo08.common.TokenStore;
import org.example.demo08.common.UserContext;
import org.example.demo08.dto.LoginDTO;
import org.example.demo08.entity.User;
import org.example.demo08.interceptor.LoginInterceptor;
import org.example.demo08.service.UserService;
import org.springframework.http.MediaType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthController.class)
//只启动MVC切片，不连MySQL
//MVC是啥意思，就是Controller吗
@Import(LoginInterceptor.class)
//拉进真实登录拦截器配合WebMvcConfig
public class AuthControllerTest {

    private final MockMvc mockMvc;
    @Autowired
    //JUnit5构造器注入必须加@Autowired
    public AuthControllerTest(MockMvc mockMvc){
        this.mockMvc=mockMvc;
    }
    //构造器注入(代码办Postman)

    @MockitoBean
    private UserService userService;
    //放进Spring容器里面的Service替身

    @MockitoBean
    private TokenStore tokenStore;
    //放进Spring容器里面的Token仓库替身

    @Test
    void register_whenWeakPassword_shouldReturn400ByValid() throws Exception{
        //故意发一个只有3位数的弱密码违反RegisterDTO的@Pattern
        String badJson = """
                {"username":"alice","password":"123"}
                """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        //这个请求头是怎么写的
                        .content(badJson))
                .andExpect(status().isBadRequest())
                //GlobalExceptionHandler返回Http400(状态行)
                .andExpect(jsonPath("$.code").value(400));
                //JSON里的code也是400(响应体的码)
        //铁证：@Valid在参数绑定入口就拦死了压根没进SUserService
        verify(userService,never()).register(any());
    }

    @Test
    void login_success_shouldReturnTokenJson() throws Exception{
        //1.arrange,教替身演习
        User user = new User();
        user.setId(1L);
        user.setUsername("alice");
        user.setRole("USER");
        when(userService.login(any(LoginDTO.class))).thenReturn(user);
        when(tokenStore.create(any(LoginUser.class))).thenReturn("mock-token-888");

        String Json= """
                {"username":"alice","password":"abc123"}
                """;

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(Json))
                .andExpect(status().isOk())//状态行
                .andExpect(jsonPath("$.code").value(200))//响应体返回码
                .andExpect(jsonPath("$.msg").value("登录成功"))//响应体信息
                .andExpect(jsonPath("$.data.token").value("mock-token-888"))
                .andExpect(jsonPath("$.data.userId").value(1))
                .andExpect(jsonPath("$.data.username").value("alice"))
                .andExpect(jsonPath("$.data.role").value("USER"))
                .andExpect(jsonPath("$.data.password").doesNotExist());

        // 铁证：/api/auth/login 不走 LoginInterceptor，绝不能残留 ThreadLocal！
        assertNull(UserContext.get(), "login 不走拦截器，绝不能在 ThreadLocal 残留用户信息！");
    }

    @Test
    void me_withValidToken_shouldReturnProfileAndClearThreadLocal() throws Exception {
        when(tokenStore.getUser("ok-token")).thenReturn(new LoginUser(7L, "alice", "ADMIN"));

        mockMvc.perform(get("/api/auth/me").header("token", "ok-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.userId").value(7))
                .andExpect(jsonPath("$.data.username").value("alice"))
                .andExpect(jsonPath("$.data.role").value("ADMIN"));

        // 铁证：请求结束后 afterCompletion 必须把当前线程 ThreadLocal 清干净！
        assertNull(UserContext.get(), "afterCompletion 必须清空 ThreadLocal，防线程池复用串号！");
    }
}

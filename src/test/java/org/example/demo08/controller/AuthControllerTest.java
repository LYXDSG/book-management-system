package org.example.demo08.controller;

import org.example.demo08.common.TokenStore;
import org.example.demo08.dto.LoginDTO;
import org.example.demo08.entity.User;
import org.example.demo08.interceptor.LoginInterceptor;
import org.example.demo08.service.UserService;
import org.springframework.http.MediaType;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.print.attribute.standard.Media;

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
        user.setUsername("alice");
        when(userService.login(any(LoginDTO.class))).thenReturn(user);
        when(tokenStore.create(anyString())).thenReturn("mock-token-888");

        String Json= """
                {"username":"alice","password":"abc123"}
                """;

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(Json))
                .andExpect(status().isOk())//状态行
                .andExpect(jsonPath("$.code").value(200))//响应体返回码
                .andExpect(jsonPath("$.msg").value("登录成功"))//响应体信息
                .andExpect(jsonPath("$.data").value("mock-token-888"));//响应体内容页分发的token

    }
}

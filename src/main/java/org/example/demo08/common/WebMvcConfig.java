package org.example.demo08.common;

import org.example.demo08.interceptor.LoginInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

@Configuration

public class WebMvcConfig implements WebMvcConfigurer {

    private final LoginInterceptor loginInterceptor;
    private final String uploadDir;
    public WebMvcConfig (LoginInterceptor loginInterceptor, @Value("${app.upload-dir:uploads}")String uploadDir){
        this.loginInterceptor=loginInterceptor;
        this.uploadDir=uploadDir;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry){
        registry.addInterceptor(loginInterceptor)
                .addPathPatterns("/api/**")
                //只管/api下的接口
                .excludePathPatterns("/api/auth/login","/api/auth/register");
                //登录接口本身当然不能要求登录
    }
    /*
    * 注意；放行GET(查询开放)的规则写在LoginInterceptor里，不在这里
    * 原因：路径匹配不认识HTTP方法，而/api/books恰恰是"GET放行，POST要登陆"
    * 另外：静态资源(/static下的html/js/css)不在/api/**范围里，天然不需要登录
    * */

    //CORS：前后端分离必备，前端5500访问后端8080需要它放行
    @Override
    public void addCorsMappings(CorsRegistry registry){
        registry.addMapping("/api/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET","PUT","POST","DELETE","OPTIONS","PATCH")
                .allowedHeaders("*")
                .maxAge(3600);
    }
    //Q：CORS介绍+系统学

    //M17IO新增，告诉SpringBoot，凡是/uploads/**开头的URL自动去本机的对应文件夹找
    //真实图片给浏览器而不是在本项目的resources文件夹里面找
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        //Q1：这一大段是干啥，toUri()是什么，URI和URL啥关系
        String location = Paths.get(uploadDir).toAbsolutePath().normalize().toUri().toString();
        //如果启动时uploads目录还不存在，toUri()末尾不会自动带/，
        //而Spring静态映射必须以/结尾，所以这里手动添加一个/
        if(!location.endsWith("/")) location+="/";
        //Q2：这里这个Handler干嘛的为啥存的路径
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location);
    }
}

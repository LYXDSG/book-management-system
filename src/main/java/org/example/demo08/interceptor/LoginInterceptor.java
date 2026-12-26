package org.example.demo08.interceptor;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.example.demo08.common.*;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Service;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
//拦截器属于SpringMVC管理，在controller之前执行，
@Service

public class LoginInterceptor implements HandlerInterceptor {

    //请求头里携带token的字段名，前后端约定好
    public static final String TOKEN_HEADER="token";

    //登录后把用户名放进request属性，后面的Controller/Service想用就取
//    public static final String LOGIN_USER="loginuser";
    //ThreadLocal版本不需要这行 26.12.25
    //Q;这两步是啥意思，这两条数据是干啥的

    private final TokenStore tokenStore;
    public LoginInterceptor(TokenStore tokenStore){
        this.tokenStore=tokenStore;
    }

    //ctrl+o可以快速选择重写方法，这里重写的afterCompletion，
    //会自动在合适的时期执行,只需调用clear()即可
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, @Nullable Exception ex) throws Exception {
        HandlerInterceptor.super.afterCompletion(request, response, handler, ex);
        UserContext.clear();
    }

    @Override
    public boolean preHandle(HttpServletRequest request , HttpServletResponse response,Object handler) throws Exception{
        //(1)跨域预检请求(浏览器发OPTIONS探路)直接放行，否则前端会被拦在门外
        if(HttpMethod.OPTIONS.matches(request.getMethod())) return true;

        //(2)查询开放：GET是只读语义，放行
//        if(HttpMethod.GET.matches(request.getMethod())) return true;
        //默认拒绝+白名单放行思维，更能保证数据安全性
        //(2+)新增查看用户个人订单拦截，公开的图书查询才放行
        String uri = request.getRequestURI();
        if(HttpMethod.GET.matches(request.getMethod())&&(uri.equals("/api/books")||(uri.startsWith("/api/books/")))) return true;

        //(3)其余方法：(POST/PUT/DELETE)必须带有效token
        String token =request.getHeader(TOKEN_HEADER);
        //读取请求头里面的token值
        LoginUser loginUser=tokenStore.getUser(token);
        //那刚刚读取的token值来找人名，找到就放行

        if(loginUser==null){
            /*
            * 关键细节：这里不能抛异常
            * 拦截器运行在DispatcherServlet调HandlerExceptionResolver之前，
            * preHandle里抛异常一般不走@RestControllerAdvice的全局处理
            * 结果就是前端收到一坨错误页，所以这里直接把401的JSON写回响应
            * */
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            //HTTP 401状态行
            response.setContentType("application/json;charset=UTF-8");
            //响应头
            response.getWriter().write(
                    "{\"code\":401,\"msg\":\"未登录或登录状态已过期，请先调用/api/auth/login获取token\",\"data\":null}"
            );
            return false;
            //中断，请求不会到达Controller
        }

        //新增角色鉴权，防垂直越权
        //Q1：这句参数是啥意思
        if(handler instanceof HandlerMethod hm){
            //反射检查注解
            RequireRole r = hm.getMethodAnnotation(RequireRole.class);
//            if(r==null&&hm.getBeanType().getAnnotation(RequireRole.class)!=null) r= hm.getBeanType().getAnnotation(RequireRole.class);
//            if(!r.value().equals(loginUser.getRole()))
            //这么写会空指针
            if(r==null) r = hm.getBeanType().getAnnotation(RequireRole.class);
            if(r!=null&&!r.value().equals(loginUser.getRole()))
            {
                //Q2：为啥这里明明属于全局异常处理中心的管理范围却要手写response
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);

                response.setContentType("application/json;charset=UTF-8");

                response.getWriter().write("{\"code\":403,\"msg\":\"无权访问,仅限管理员操作\",\"data\":null}");

                return false;
                //写在UserContext之前最干净，拒掉连ThreadLocal都不碰
            }

        }


        //(4)认出用户了，存进request，后面需要"当前登陆人"的地方直接取
//        request.setAttribute(LOGIN_USER,username);
//        改用ThreadLocal 26.12.25
        UserContext.set(loginUser);


        return true;
        //放行
    }


}

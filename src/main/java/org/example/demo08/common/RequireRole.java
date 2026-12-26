package org.example.demo08.common;
//自定义注解

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target({ElementType.METHOD,ElementType.TYPE})
//既能贴整个方法，又可以贴整个类
@Retention(RetentionPolicy.RUNTIME)
//运行时生效

public @interface RequireRole {
    String value();
}
//Q：自定义注解规则忘了，顺便复习一下反射

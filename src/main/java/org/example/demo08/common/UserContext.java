package org.example.demo08.common;

public class UserContext {
    //Q1：为啥这里要用LoginUser类型？
    private static final ThreadLocal<LoginUser> HOLDER =new ThreadLocal<>();

    public static void set(LoginUser user){
        HOLDER.set(user);
    }

    public static LoginUser get(){
       return HOLDER.get();
    }

    //注意防空指针
    public static Long getUserId(){
        LoginUser u = HOLDER.get();
        return u==null?null:u.getUserId();
    }

    public static String getUsername(){
        LoginUser u = HOLDER.get();
        return u==null?null:u.getUsername();
    }

    public static String getRole(){
        LoginUser u = HOLDER.get();
        return u==null?null:u.getRole();
    }

    public static void clear(){
        HOLDER.remove();
    }
}

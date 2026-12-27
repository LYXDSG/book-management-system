package org.example.demo08.common;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Service

public class TokenStore {
//    private final Map<String,String> tokens=new ConcurrentHashMap<>();
    //修改为ThreadLocal版本 26.12.25
//    private final Map<String,LoginUser> tokens=new ConcurrentHashMap<>();
    //修改为Redis版本 26.12.27

    private final ObjectMapper objectMapper;
    private final StringRedisTemplate srt;
    public TokenStore(ObjectMapper objectMapper,StringRedisTemplate srt){
        //Q1：为啥Redis是像其他Mapper一样构造器注入，也没写这个Mapper啊
        this.objectMapper=objectMapper;
        this.srt=srt;
    }

//    //登录成功时调用，生成一个随机token，记住它属于哪个用户
//    public String create (String username){
//        //UUID生成本机不重复字符串，去掉横线短一点
//        String token = UUID.randomUUID().toString().replace("-","");
//        tokens.put(token,username);
//        return token;
//    }

//    public String create(LoginUser loginUser) {
//        String token = UUID.randomUUID().toString().replace("-","");
//        tokens.put(token,loginUser);
//        return token;
//    }

    public String create (LoginUser loginUser){
        String token = UUID.randomUUID().toString().replace("-","");
        //转成JSON字符串
        //Q2：为啥要这层转JSON呢，不能直接存字符串吗
        String json = objectMapper.writeValueAsString(loginUser);
        //存入Redis并设24小时过期，token对应loginUser
        srt.opsForValue().set(RedisKeys.tokenKey(token),json,RedisKeys.TOKEN_TTL);

        return token;
    }

    //拦截器调用，token有效就返回用户名，无效过期就返回null
//    public String getUsername(String token){
//        if(token==null||token.isBlank()) return null;
//        return tokens.get(token);
//        //map里get(key)取value值
//    }

//    public LoginUser getUser(String token){
//        if(token==null||token.isBlank()) return null;
//        return tokens.get(token);
//    }

    public LoginUser getUser(String token){
        if(token==null||token.isBlank()) return null;//判空
        //从Redis查字符串
        String json = srt.opsForValue().get(RedisKeys.tokenKey(token));
        if(json==null||json.isBlank()) return null;
        //反序列化转成Java对象返回
        return objectMapper.readValue(json,LoginUser.class);
    }

    //注销时调用，删掉这个token
//    public void remove (String token ){
//        tokens.remove(token);
//    }
    public void remove(String token){
        if(token==null||token.isBlank()) return;
        srt.delete(RedisKeys.tokenKey(token));
    }
}

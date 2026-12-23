package org.example.demo08.service;

import org.example.demo08.common.BusinessException;
import org.example.demo08.dto.LoginDTO;
import org.example.demo08.dto.RegisterDTO;
import org.example.demo08.entity.User;
import org.example.demo08.mapper.UserMapper;
import org.example.demo08.service.impl.UserServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;


//告诉JUnit5，启用Mockito替身引擎（不启动Spring，0.2秒秒跑）
@ExtendWith(MockitoExtension.class)
public class UserServiceImplTest {

    @Mock
    private UserMapper userMapper;
    //假替身1，绝不连真的mysql

    @Mock
    private PasswordEncoder passwordEncoder;
    //假替身2，省去真算BCrypt

    @InjectMocks
    private UserServiceImpl userService;
    //真正主角，Mockito自动把上面俩替身注入它的构造器

    @Test
    void register_success_shouldTrimAndEncodePassword(){
    //1.Arrange,准备阶段，造假入参，给@Mock替身发台词剧本
        RegisterDTO dto=new RegisterDTO();
        dto.setUsername(" alice ");
        //故意加空格，顺便测试.trim();是否生效
        dto.setPassword("abc123");

        //给替身发台词，当有人查"alice"时，假装数据库里没有（返回null）
        when(userMapper.findByName("alice")).thenReturn(null);
        when(passwordEncoder.encode("abc123")).thenReturn("$2a$10$fakeHash");
        //注意，when().thenReturn()只是提前排练剧本，此时还没没有真正调register()

    //2.Act真正执行的被测方法
        User result = userService.register(dto);

    //3.Assert断言返回值+校验替身动作，
        assertEquals("alice",result.getUsername());
        //空格已去
        assertEquals("$2a$10$fakeHash",result.getPassword());
        //存的是不是密文

        verify(userMapper,times(1)).insert(any(User.class));
        //确实插库了一次（verify()主要是用来监控Mock替身的）
    }
    //铁律：一个@Test方法只测一种场景（成功写一个测试，重名报错另写一个测试），不要全塞在一起

    //assertEqyals()和verify()都是校验，前者来自JUnit5，只看结果，看方法返回值或者抛出的异常究竟对不对
    //后者来自Mockito主要是过程监控，看验证过程有没有调用Mock替身，调用了几次
    @Test
    void register_whenUsernameExists_shouldThrowAndSkipBCrypt(){
        //1.假装查重命中，库里已经有alice了
        RegisterDTO dto = new RegisterDTO();
        dto.setUsername("alice");
        dto.setPassword("abc123");

        User existing = new User();
        existing.setUsername("alice");
        when(userMapper.findByName("alice")).thenReturn(existing);

        //2.Act&3.Assert:断言一定抛出BusinessExcepton（有这个说明findByName()方法生效了）
        BusinessException ex = assertThrows(BusinessException.class,()->userService.register(dto));

        assertEquals(400,ex.getCode());
        assertEquals("用户名已存在",ex.getMessage());

        //验收，重名直接打回，压根没白算Bcrypt，也没insert。检查替身是否有相应动作
        verify(passwordEncoder,never()).encode(anyString());
        verify(userMapper,never()).insert(any(User.class));
    }

    @Test
    void register_whenInsertManyInOneTime_shouldThrow(){
        //1.假装库里还没有alice
        RegisterDTO dto = new RegisterDTO();
        dto.setUsername("alice");
//        dto.setPassword("$2a$10$fakeHash");写成真密文了，输入应该是正常密码
        dto.setPassword("abc123");

        //给替身发台词，findByName(alice)时返回null
        when(userMapper.findByName("alice")).thenReturn(null);
        when(passwordEncoder.encode("abc123")).thenReturn("$2a$10$fakeHash");
        //PotentialStubbingProblem这个报错就表示参数和实际传的不一样

//        User user =new User();
//        //这个User没见传呢，是直接用的正儿八经实体类里的吗？
//        user.setUsername("alice");
//        user.setPassword("$2a$10$fakeHash");
        //这里不要新建User，新建一个那还测啥，直接测方法里的，下面表示有任何user对象传进来都报错
        when(userMapper.insert(any(User.class))).thenThrow(new DuplicateKeyException("duplicate"));
        //Spring的DuplicateKeyException()没有无参构造，必须带个参数才能造出来，正常项目里spring会把数据库报错那一行粘出来，
        //但是测试项目没有这个，所以要填一个占位符，没有实际意义填啥都行。

        //Act
        BusinessException ex = assertThrows(BusinessException.class,()->userService.register(dto));
        assertEquals(400,ex.getCode());
        assertEquals("用户名已存在",ex.getMessage());

        verify(passwordEncoder,times(1)).encode(anyString());
        verify(userMapper,times(1)).insert(any(User.class));
    }

    @Test
    //成功登录测试
    void login_success_shouldTrimAndMatchesPassword(){
        //1.arrange
        LoginDTO dto = new LoginDTO();
        dto.setUsername(" alice ");
        dto.setPassword("abc123");

        User dbUser = new User();
        dbUser.setUsername("alice");
        dbUser.setPassword("$2a$10$fakeHash");
        when(userMapper.findByName("alice")).thenReturn(dbUser);
        //这个thenRetuen的参数到底是啥，我看是@Nullable＋T泛型，这个注解是啥意思，为啥我往里直接传"alice"报错，只能传对象
        //哦好像灵光乍现突然明白了，模拟的是findByName()方法所以返回值也要和这个方法一样只能用对象不能直接传字符串。不过是如何做到的呢，@Nullable有啥魔力
        //@Nollable没啥魔法，只是说此处可以为null而已，功能完全由泛型+参数完成
        when(passwordEncoder.matches(dto.getPassword(),dbUser.getPassword())).thenReturn(true);

        //2.Act
        User result = userService.login(dto);

        //3.Assert
        assertNotNull(result);
        assertEquals("alice",result.getUsername());

        verify(userMapper,times(1)).findByName(anyString());
        verify(passwordEncoder,times(1)).matches(anyString(),anyString());
    }

    @Test
    //用户不存在，应该findByName()直接退出，不能进matches
    void login_whenUsernameNotExists_shouldThrowAndSkipBCrypt(){
        //1.arrange
        LoginDTO dto = new LoginDTO();
        dto.setUsername("alice");
        dto.setPassword("abc123");

        when(userMapper.findByName("alice")).thenReturn(null);

        //2.act&assert
        BusinessException ex = assertThrows(BusinessException.class,()->userService.login(dto));

        assertEquals(400,ex.getCode());
        assertEquals("用户名或密码错误",ex.getMessage());

        verify(userMapper,times(1)).findByName(anyString());
        verify(passwordEncoder,never()).matches(anyString(),anyString());
    }

    @Test
    //密码错误,也应该抛BusinessException
    void login_whenPasswordWrong_shouldThrowAndMisMatches() {
        //1.arrange
        LoginDTO dto = new LoginDTO();
        dto.setUsername("alice");
        dto.setPassword("wrongPwd");

        User dbUser = new User();
        dbUser.setUsername("alice");
        dbUser.setPassword("$2a$10$fakeHash");
        when(userMapper.findByName("alice")).thenReturn(dbUser);
        when(passwordEncoder.matches(dto.getPassword(),dbUser.getPassword())).thenReturn(false);

        //2.act&assert
        BusinessException ex = assertThrows(BusinessException.class,()->userService.login(dto));

        assertEquals(400,ex.getCode());
        assertEquals("用户名或密码错误",ex.getMessage());

        verify(userMapper,times(1)).findByName(anyString());
        verify(passwordEncoder,times(1)).matches(anyString(),anyString());
    }
}

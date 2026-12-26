package org.example.demo08.controller;

import org.example.demo08.common.BusinessException;
import org.example.demo08.common.LoginUser;
import org.example.demo08.common.PageResult;
import org.example.demo08.common.TokenStore;
import org.example.demo08.dto.BookDTO;
import org.example.demo08.dto.BookQuery;
import org.example.demo08.entity.Book;
import org.example.demo08.interceptor.LoginInterceptor;
import org.example.demo08.service.BookService;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;


import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;


@WebMvcTest(BookController.class)
@Import(LoginInterceptor.class)
public class BookControllerTest {

    private final MockMvc mockMvc;
    @Autowired
    public BookControllerTest(MockMvc mockMvc){
        this.mockMvc=mockMvc;
    }

    @MockitoBean
    private BookService bookService;

    @MockitoBean
    private TokenStore tokenStore;

    @Test
    void deleteBooksWithoutToken_shouldBeBanned() throws Exception{//controller包含受检异常所以要throwException
        //1.arrange 根本进不到delete方法，排练都不需要
        //2.act&3.assert
        mockMvc.perform(delete("/api/books/1"))
                //delete请求头请求体都不需要
                .andExpect(status().isUnauthorized())
                //状态行401没登陆
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.msg").value("未登录或登录状态已过期，请先调用/api/auth/login获取token"))
//                .andExpect(jsonPath("$.data").value(null));
        //为啥这里不能测返回的data，这个响应体不是Interceptor写的吗，写的data就是null啊
                .andExpect(jsonPath("$.data").value(nullValue()));
        //.value()里面有多个同名重载方法，直接填null无法判断到底是哪个方法，所以要限定
        verify(bookService,never()).delete(anyLong());
    }

    @Test
    void getMessageWithoutTokenIsOk() throws Exception{
        //1.arrange
        PageResult<Book> pr =new PageResult<Book>();
        when(bookService.page(any(BookQuery.class))).thenReturn(pr);
        //返回一个空结果即可

        //2.act&3.assert
        mockMvc.perform(get("/api/books?page=1&size=3&keyword=java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.msg").value("成功"))
                .andExpect(jsonPath("$.data.total").value(0));
        //Q：data.title是啥意思
        //A；这里写错了，应该是data.total,title是book的值，
        //如果列表里有书的话可以链式调用data.list[0].title链比较，但是这里列表为空所以直接比值就行

//                .andExpect(jsonPath("$.data").value(pr));
        //Q：为啥这里这个data测出来不是同一个对象，按理说靠演员传的假对象验证的时候data不应该也是一个对象吗为啥报错
        //另一个对象是哪里来的？
        //A：这种测试千万别用对象来测，这里虽然pr的值确实应该和data里面的一样，但原来那个pr已经被序列化成了纯文本了，
        //然后才存进的data，按理说应该报数据类型不匹配的错，但由于spring识别到value()里面放的是一个pr对象，
        //所以又自动造了一个新的PageResult对象来和pr比较，但经过了序列化和反序列化这两个的地址必然不同，所以即使
        //值相同也会报对象不同的错。所以这部分的比较都不用对象比较而是比较字段的值
        verify(bookService,times(1)).page(any(BookQuery.class));
    }

    @Test
    void deleteAFakeBookWithToken_shouldReturn404() throws Exception{
        //1.arrange
        when(tokenStore.getUser("ok-token")).thenReturn(new LoginUser(1L, "admin", "ADMIN"));
        //名字随便回，回了就能通过token那关
        //这个token随机生成的怎么模拟，为啥这里的token填的这个.
        //看到下面请求头里出现token了正常流程的token也是先通过随机生成然后装到请求头里面吗
        //具体路径是怎样的.
        //A；
        //1.前端调POST，用户名密码正确后AuthController调用tokenStore.create("alice")用UUID随机生成一串码(比如"q12ewr...")
        //存进tokenStore里面造的Map(key="q12ewr..."->value=""alice)，放进JSON里返给前端
        //2.前端收到后存进浏览器localStorage
        //3.以后每次调POST/PUT/DELETE，前端自动把这串码塞进HTTP请求头token: q12ewr...;
        //4.LoginInterceptor从request.getHeader("token")里取出码去查tokenStore.getUsername(q12ewr...)，
        //查出alice后放行，查出null拦住返回401

        //Q；这个header和contentType又是啥关系，包含吗，默认只有后者，如果有其他信息比如token才变成header？
        //A；没错，header就是包含contentType，contentType用得最多所以有单独的简化写法，contentType表示的是请求体的类型。

        //新语法，因为delete是void方法没有返回值所以必须倒着写
        doThrow(new BusinessException(404,"要删除的图书不存在：id=1")).when(bookService).delete(anyLong());

        //2.act&3.assert
        mockMvc.perform(delete("/api/books/1")
                .header("token","ok-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.msg").value("要删除的图书不存在：id=1"));
        verify(bookService,times(1)).delete(anyLong());
    }

    @Test
    void deleteBookAsNormalUser_shouldReturn403() throws Exception {
        when(tokenStore.getUser("user-token")).thenReturn(new LoginUser(2L, "alice", "USER"));

        mockMvc.perform(delete("/api/books/1")
                        .header("token", "user-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verify(bookService, never()).delete(anyLong());
    }
}

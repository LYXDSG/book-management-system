package org.example.demo08.controller;

import org.example.demo08.common.LoginUser;
import org.example.demo08.common.PageResult;
import org.example.demo08.common.TokenStore;
import org.example.demo08.common.UserContext;
import org.example.demo08.dto.AdminBookQuery;
import org.example.demo08.dto.AdminOrderQuery;
import org.example.demo08.entity.Book;
import org.example.demo08.interceptor.LoginInterceptor;
import org.example.demo08.service.BookService;
import org.example.demo08.service.FileStorageService;
import org.example.demo08.service.OrderService;
import org.example.demo08.vo.AdminOrderVO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({AdminBookController.class, AdminOrderController.class})
@Import(LoginInterceptor.class)
public class AdminRbacControllerTest {

    private final MockMvc mockMvc;

    @Autowired
    public AdminRbacControllerTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @MockitoBean
    private BookService bookService;

    @MockitoBean
    private FileStorageService fileStorageService;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private TokenStore tokenStore;

    @Test
    void adminOrders_withoutToken_shouldReturn401() throws Exception {
        mockMvc.perform(get("/api/admin/orders"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        verify(orderService, never()).listAllOrders(any());
        assertNull(UserContext.get());
    }

    @Test
    void adminOrders_asNormalUser_shouldReturn403AndNotTouchThreadLocal() throws Exception {
        when(tokenStore.getUser("user-token")).thenReturn(new LoginUser(2L, "alice", "USER"));

        mockMvc.perform(get("/api/admin/orders").header("token", "user-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verify(orderService, never()).listAllOrders(any());
        assertNull(UserContext.get(), "403 拦截时绝不能污染 ThreadLocal");
    }

    @Test
    void adminBooks_asNormalUser_shouldReturn403() throws Exception {
        when(tokenStore.getUser("user-token")).thenReturn(new LoginUser(2L, "alice", "USER"));

        mockMvc.perform(get("/api/admin/books").header("token", "user-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verify(bookService, never()).pageForAdmin(any());
        assertNull(UserContext.get());
    }

    @Test
    void adminOrders_asAdmin_shouldReturn200WithBuyerUsername() throws Exception {
        when(tokenStore.getUser("admin-token")).thenReturn(new LoginUser(1L, "rootAdmin", "ADMIN"));

        AdminOrderVO vo = new AdminOrderVO();
        vo.setId(10L);
        vo.setOrderNo("ORD123456");
        vo.setUsername("alice");
        vo.setStatus("PAID");
        when(orderService.listAllOrders(any(AdminOrderQuery.class)))
                .thenReturn(new PageResult<>(1, 1, 10, List.of(vo)));

        mockMvc.perform(get("/api/admin/orders?page=1&size=10&status=PAID").header("token", "admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].orderNo").value("ORD123456"))
                .andExpect(jsonPath("$.data.list[0].username").value("alice"));

        verify(orderService, times(1)).listAllOrders(any(AdminOrderQuery.class));
        assertNull(UserContext.get(), "请求结束后 afterCompletion 必须清理 ThreadLocal");
    }

    @Test
    void adminBooks_asAdmin_shouldReturn200() throws Exception {
        when(tokenStore.getUser("admin-token")).thenReturn(new LoginUser(1L, "rootAdmin", "ADMIN"));

        Book b = new Book();
        b.setId(3L);
        b.setTitle("已下架测试书");
        b.setStatus(0);
        when(bookService.pageForAdmin(any(AdminBookQuery.class)))
                .thenReturn(new PageResult<>(1, 1, 10, List.of(b)));

        mockMvc.perform(get("/api/admin/books?status=0").header("token", "admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.list[0].status").value(0));

        verify(bookService, times(1)).pageForAdmin(any(AdminBookQuery.class));
        assertNull(UserContext.get());
    }

    @Test
    void uploadCover_asNormalUser_shouldReturn403() throws Exception {
        when(tokenStore.getUser("user-token")).thenReturn(new LoginUser(2L, "alice", "USER"));
        MockMultipartFile file = new MockMultipartFile("file", "cover.png", "image/png", new byte[]{1, 2, 3});

        mockMvc.perform(multipart("/api/admin/books/cover").file(file).header("token", "user-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        verify(fileStorageService, never()).saveBookCover(any());
        assertNull(UserContext.get());
    }

    @Test
    void uploadCover_asAdmin_shouldReturn200WithCoverUrl() throws Exception {
        when(tokenStore.getUser("admin-token")).thenReturn(new LoginUser(1L, "rootAdmin", "ADMIN"));
        when(fileStorageService.saveBookCover(any())).thenReturn("/uploads/covers/demo123.png");
        MockMultipartFile file = new MockMultipartFile("file", "cover.png", "image/png", new byte[]{1, 2, 3});

        mockMvc.perform(multipart("/api/admin/books/cover").file(file).header("token", "admin-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("/uploads/covers/demo123.png"));

        verify(fileStorageService, times(1)).saveBookCover(any());
        assertNull(UserContext.get());
    }
}

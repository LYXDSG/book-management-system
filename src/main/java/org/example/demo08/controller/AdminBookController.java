package org.example.demo08.controller;


import jakarta.validation.Valid;
import org.example.demo08.common.PageResult;
import org.example.demo08.common.RequireRole;
import org.example.demo08.common.Result;
import org.example.demo08.dto.AdminBookQuery;
import org.example.demo08.dto.BookStatusDTO;
import org.example.demo08.entity.Book;
import org.example.demo08.service.BookService;
import org.example.demo08.service.FileStorageService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/admin/books")
@RequireRole("ADMIN")
public class AdminBookController {
    private final BookService bookService;
    private final FileStorageService fileStorageService;
    public AdminBookController(BookService bookService,FileStorageService fileStorageService){
        this.bookService=bookService;
        this.fileStorageService=fileStorageService;
    }

    @PatchMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestBody @Valid BookStatusDTO dto){
        //这里不用@PathVariable Integer status的原因：
        //1.方便拓展：以后如果像加一个新字段，比如下架原因reason，直接在DTO里面改就行，不用改逻辑
        //2.语义分工更清晰：用了DTO之后路径上直接/3/status就知道是改三号书的状态，body里面写status的值，
        //不用的话需要在路径上写status的值，语义模糊
        //3.能够直接用DTO层的注解帮助验证是否合法
        //4.什么时候用@PathVariable？
        //只有定位唯一资源的 ID / 标识（比如 {id}），
        //以及无副作用的查询过滤放 @RequestParam（如 ?page=1&size=10&status=PAID）；
        //凡是写操作（POST/PUT/PATCH）要改的业务字段，
        //哪怕现在只有 1 个，都装进小 DTO 放 JSON Body。
        bookService.updateStatus(id,dto.getStatus());
        return Result.ok(dto.getStatus()==1?"已上架":"已下架",null);

    }

    @GetMapping
    public Result<PageResult<Book>>page(@Valid AdminBookQuery query){
        return Result.ok("获取成功",bookService.pageForAdmin(query));
    }

    @PostMapping("/cover")
    public Result<String> uploadCover(@RequestParam("file")MultipartFile file){
        String coverUrl = fileStorageService.saveBookCover(file);
        return Result.ok("上传成功",coverUrl);
    }
}

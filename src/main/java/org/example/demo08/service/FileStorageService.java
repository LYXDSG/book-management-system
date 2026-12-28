package org.example.demo08.service;

import org.example.demo08.common.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;



@Service
//Q3：这个Service直接写业务而不是接口感觉和其他几个接口不太契合，有没有其他存放方式
public class FileStorageService {
    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);
    //Q1：为啥最大是2MB，不是已经处理过了吗还能2MB？
    private static final long MAX_SIZE=2L*1024*1024;
    //Q2：EXTS和MIMES是啥意思，为啥这里要这么命名
    private static final Set<String> ALLOWED_EXTS = Set.of(".jpg",".jpeg",".png",".webp");

    private static final Set<String> ALLOWED_MIMES = Set.of("image/jpeg","image/png","image/webp");

    private final String uploadDir;

    public FileStorageService(@Value("${app.upload-dir:uploads}")String uploadDir){
        this.uploadDir=uploadDir;
    }

    public String saveBookCover(MultipartFile file){
        //1.判空与大小
        if(file==null||file.isEmpty()) throw new BusinessException(400,"请选择要上传的封面图片");
        if(file.getSize()>MAX_SIZE) throw new BusinessException(400,"封面图片大小不能超过2MB");

        //2.校验后缀白名单
        String original = file.getOriginalFilename();
            //判空并找最后一个点，后面就是后缀名
        int dot =(original==null)?-1:original.lastIndexOf('.');
        //Q4；这里这个lastIndexOf()方法是怎么用的，没有.会返回什么
        if(dot<0||dot==original.length()-1) throw new BusinessException(400,"文件名缺少有效后缀");
            //截后缀转小写
        //Q5：解析一下这句，substring()和toLowerCase()的常用用法，为啥这里要转小写转小写方法里面的那串是啥意思
        String ext=original.substring(dot).toLowerCase(Locale.ROOT);

        if(!ALLOWED_EXTS.contains(ext)) throw new BusinessException(400,"仅支持jpg/jpeg/png/webp 格式文件");

        //3.校验MIME类型
        String contentType = file.getContentType();
        if(contentType==null||!ALLOWED_MIMES.contains(contentType.toLowerCase(Locale.ROOT))) throw new BusinessException(400,"文件类型非法，请上传真实图片");

        //4.UUID重命名+NIO.2建目录落盘
        //Q6：为什么一定要把UUID里面的-去掉，属于非法字符不能入库吗
        String newName = UUID.randomUUID().toString().replace("-","")+ext;
        //Q7：这句是啥意思精析一下
        Path dir = Paths.get(uploadDir,"covers").toAbsolutePath().normalize();
        //Q8：为啥这里要用try-catch，因为Business不包括IO这种受检异常吗
        //这里的几个方法又是什么用法，再帮我复习一下异常变量e需要怎么处理，换成其他类型的异常抛出即可吗
        try{
            Files.createDirectories(dir);
            file.transferTo(dir.resolve(newName));}
        catch(IOException e){
            log.error("保存图书封面失败", e);
            throw new BusinessException(500,"封面保存失败，请稍后再试");
        }

        //5.返回相对访问URL
        return "/uploads/covers/"+newName;
    }
}

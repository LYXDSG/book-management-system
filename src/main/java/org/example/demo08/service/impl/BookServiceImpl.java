package org.example.demo08.service.impl;

import org.example.demo08.common.BusinessException;
import org.example.demo08.common.PageResult;
import org.example.demo08.common.RedisKeys;
import org.example.demo08.dto.AdminBookQuery;
import org.example.demo08.dto.BookQuery;
import org.example.demo08.mapper.BookMapper;
import org.example.demo08.mapper.OrderMapper;
import org.example.demo08.service.BookService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.example.demo08.entity.Book;
import tools.jackson.databind.ObjectMapper;
//import java.awt.print.Book;
//已在系统自动导入中排除此项导入，ctrl+Alt+s可快速调出设置
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

@Service

public class BookServiceImpl implements BookService {

    private final BookMapper bookMapper;
    private final OrderMapper orderMapper;
    private final ObjectMapper objectMapper;
    private final StringRedisTemplate srt;

    public BookServiceImpl(BookMapper bookMapper,OrderMapper orderMapper,ObjectMapper objectMapper,StringRedisTemplate srt)
    {
        this.bookMapper=bookMapper;
        this.orderMapper=orderMapper;
        this.objectMapper=objectMapper;
        this.srt=srt;
    }

    @Override
    public PageResult<Book> page(BookQuery query){
        //(1)业务规则，关键词null统一转成空串，这样SQL里的'%%'才能匹配全部（=纯分页）
        String keyword =query.safeKeyword();

        //(2)先查总数：为零就直接返回空列表，省掉一次没必要的查询
        long total =bookMapper.countByKeyword(keyword);
        if(total==0) return new PageResult<>(0,query.getPage(),query.getSize(), List.of());

        //(3)再查当前页数据： offset由BookQuery算好，Service不关心公式细节
        List<Book> list=bookMapper.pageByKeyword(keyword,query.offset(),query.getSize(),query.safeSortBy(),query.safeOrder());
        //Mapper接口类的实现类由MyBatis自动生成，直接用方法就行
        //MyBatis是如何生成具体实现类的，实现类里面的逻辑是啥，是SQL语句决定的吗
        return new PageResult<>(total,query.getPage(),query.getSize(),list);

    }

    @Override
    public PageResult<Book> pageForAdmin(AdminBookQuery query){
        String keyword =query.safeKeyword();
        long total =bookMapper.countForAdmin(query.getStatus(),keyword);
        if(total==0) return new PageResult<>(0,query.getPage(),query.getSize(), List.of());
        List<Book> list=bookMapper.pageForAdmin(query.getStatus(),keyword,query.safeSortBy(),query.safeOrder(),query.offset(),query.getSize());
        return new PageResult<>(total,query.getPage(),query.getSize(),list);
    }

//    @Override
//    public Book getById(Long id){
////        if(bookMapper.findById(id)==null) throw new BusinessException(404,"图书不存在：id="+id);
////        return bookMapper.findById(id);
//        Book book = bookMapper.findById(id);
//        if(book == null) throw new BusinessException(404,"图书不存在：id="+id);
//        return book;
//    }

    @Override    //Redis版 26.12.27
    public Book getById(Long id){
        //1.拼出唯一key
        String key = RedisKeys.bookDetailKey(id);
        //2.先查Redis
        String cached = srt.opsForValue().get(key);
        //3.判断缓存是否命中
        if(cached!=null){
            //先看是没有"NULL"占位，如果有，说明已经查过库了，确认没有书。没有的话就是真的
            //Q1；还是没太懂这里这个顺序，再帮我强化一下
            if(RedisKeys.NULL_CACHE_VALUE.equals(cached))throw new BusinessException(404,"图书不存在id="+id);
            return objectMapper.readValue(cached,Book.class);
        }
        //4.缓存未命中，回源头查MySQL
        Book book = bookMapper.findById(id);
        if(book==null){
//            cached="NULL"; 不能直接这么赋值，每次find都会创建新的cached，只改这里的没用，要改Redis的
            //Q2：为啥非要给NULL赋值成那么大一堆，写起来不是更麻烦吗，为了区分不同NULL吗
            srt.opsForValue().set(RedisKeys.bookDetailKey(id),RedisKeys.NULL_CACHE_VALUE,RedisKeys.NULL_CACHE_TTL);
            throw new BusinessException(404,"图书不存在id="+id);
        }
        //查到书了，给Redis赋值然后再返回
        Duration ttl = RedisKeys.BOOK_DETAIL_TTL.plusSeconds(ThreadLocalRandom.current().nextLong(300));
        //book对象转JSON
        String json = objectMapper.writeValueAsString(book);
        srt.opsForValue().set(RedisKeys.bookDetailKey(id),json,ttl);
        return book;
    }



    @Override
    @Transactional(rollbackFor=Exception.class)
    //@Transactional,这个方法里的数据库操作都在一个事务里
    //加了这个rollbackFor=Exception.class,受检异常也回滚(默认不回滚)
    public Long create (Book book){
        bookMapper.insert(book);
        return book.getId();
        //id由insert回填，详见bookMapper
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public void update(Long id,Book book){
        //先确认存在再修改，让改一个不存在的id返回404而不是改成功但没变
        if(bookMapper.findById(id)==null) throw new BusinessException(404,"图书不存在：id="+id);
        book.setId(id);
        //再兜一层，以Service收到的id为准
        //Q；兜一层啥意思
        //就是要把传入的book参数的id改成和参数传的那个id，
        //不然update不会找参数传的那个id的位置修改而是根据book的id来改
        bookMapper.update(book);
        //修改成功后改Redis
        srt.delete(RedisKeys.bookDetailKey(id));

    }

    @Override
    @Transactional(rollbackFor=Exception.class)
//    public void delete(Long id){
//        int rows =bookMapper.deleteById(id);
//        //返回值=真正删掉的行数
//        if(rows==0) throw new BusinessException(404,"要删除的图书不存在：id="+id);
//    }
    //Q；为啥删除的要用这种写法，能不能也用修改的那种判断id存在与否的方法
    //A：没必要浪费一次查询的功夫，直接用row就能判断到底删没删,
    // 因为其实delete底层也用了带where的sql语句找过一遍了，不用重复找

    //新版删除，如果存在历史订单则不能删除，改为下架
    public void delete(Long id){
        //有历史订单改为下架
        if(orderMapper.countByBookId(id)>0) throw new BusinessException(400,"该图书已有历史订单请改用下架");
        int rows = bookMapper.deleteById(id);
        if(rows==0) throw new BusinessException(404,"要删除的图书不存在：id="+id);
        srt.delete(RedisKeys.bookDetailKey(id));
    }

    @Override
    @Transactional(rollbackFor=Exception.class)
    public void updateStatus(Long id,Integer status){
        if(status==null||(status!=0&&status!=1)) throw new BusinessException(400,"status不能为null，只能是1（在售），0（下架）");
        int rows = bookMapper.updateStatus(id,status);
        if(rows==0) throw new BusinessException(404,"要修改的图书不存在：id="+id);
        srt.delete(RedisKeys.bookDetailKey(id));
    }
}

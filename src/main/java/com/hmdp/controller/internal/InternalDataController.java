package com.hmdp.controller.internal;

import com.hmdp.common.Result;
import com.hmdp.domain.po.Blog;
import com.hmdp.domain.po.BlogComments;
import com.hmdp.domain.po.Shop;
import com.hmdp.service.IBlogCommentsService;
import com.hmdp.service.IBlogService;
import com.hmdp.service.IShopService;
import com.hmdp.service.IVoucherService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 内部数据接口：只给 Python 侧用（RAG 灌库 + MCP 工具）。
 *
 * 安全边界和 InternalShopController 一样：挂在 /internal/** 下，
 * 由 InternalTokenInterceptor 校验 X-Internal-Token，浏览器直接访问一律 401。
 *
 * 为什么用「游标分页」而不是 page/size：
 * 灌库是一次性全量扫描，offset 分页越翻越慢（MySQL 要跳过前面所有行），
 * 而且翻页期间如果有新增，会漏数据或重复。按 id > afterId 走主键索引，
 * 稳定且开销恒定。调用方拿到条数 < size 就说明到底了。
 */
@RestController
@RequestMapping("/internal/v1")
public class InternalDataController {

    /** 单次最多返回 200 条，防止一次请求把内存打爆 */
    private static final int MAX_SIZE = 200;

    @Resource
    private IShopService shopService;

    @Resource
    private IBlogService blogService;

    @Resource
    private IBlogCommentsService blogCommentsService;

    @Resource
    private IVoucherService voucherService;

    /**
     * 按 id 游标拉店铺。
     * 首次调用 afterId 传 0，之后传上一批最后一条的 id。
     */
    @GetMapping("/shops")
    public Result listShops(@RequestParam(value = "afterId", defaultValue = "0") Long afterId,
                            @RequestParam(value = "size", defaultValue = "100") int size) {
        int limit = clamp(size);
        List<Shop> shops = shopService.lambdaQuery()
                .gt(Shop::getId, afterId)
                .orderByAsc(Shop::getId)
                .last("LIMIT " + limit)
                .list();
        return Result.ok(shops);
    }

    /**
     * 店铺的券列表。
     * 直接复用业务侧的 queryVoucherOfShop：它 join 了 tb_seckill_voucher，
     * 能带出库存和起止时间，比在这里另写一条 SQL 靠谱。
     */
    @GetMapping("/shops/{shopId}/vouchers")
    public Result listVouchers(@PathVariable("shopId") Long shopId) {
        return voucherService.queryVoucherOfShop(shopId);
    }

    /** 按 id 游标拉笔记 */
    @GetMapping("/blogs")
    public Result listBlogs(@RequestParam(value = "afterId", defaultValue = "0") Long afterId,
                            @RequestParam(value = "size", defaultValue = "100") int size) {
        int limit = clamp(size);
        List<Blog> blogs = blogService.lambdaQuery()
                .gt(Blog::getId, afterId)
                .orderByAsc(Blog::getId)
                .last("LIMIT " + limit)
                .list();
        return Result.ok(blogs);
    }

    /** 单篇笔记原文，MCP 的「查笔记」工具用 */
    @GetMapping("/blogs/{id}")
    public Result getBlog(@PathVariable("id") Long id) {
        Blog blog = blogService.getById(id);
        return blog == null ? Result.fail("笔记不存在") : Result.ok(blog);
    }

    /**
     * 笔记下的一级评论，按点赞数取前 limit 条。
     * status = false 即 0（正常），被举报和禁止查看的不进知识库。
     */
    @GetMapping("/blogs/{id}/comments")
    public Result listComments(@PathVariable("id") Long id,
                               @RequestParam(value = "limit", defaultValue = "20") int limit) {
        int size = clamp(limit);
        List<BlogComments> comments = blogCommentsService.lambdaQuery()
                .eq(BlogComments::getBlogId, id)
                .eq(BlogComments::getStatus, false)
                .orderByDesc(BlogComments::getLiked)
                .last("LIMIT " + size)
                .list();
        return Result.ok(comments);
    }

    /** 把 size 夹在 1~MAX_SIZE，避免调用方传 0 或 100000 */
    private int clamp(int size) {
        if (size < 1) {
            return 1;
        }
        return Math.min(size, MAX_SIZE);
    }
}
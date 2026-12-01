package com.hmdp.controller;

import com.hmdp.client.AgentClient;
import com.hmdp.common.Result;
import com.hmdp.common.context.UserHolder;
import com.hmdp.domain.dto.UserDTO;
import com.hmdp.domain.po.AiTask;
import com.hmdp.domain.po.Blog;
import com.hmdp.service.IAiTaskService;
import com.hmdp.service.IBlogService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AI 能力入口。浏览器只调用这里，Python 永远藏在后面。
 */
@RestController
@RequestMapping("/ai")
public class AiSkillController {

    @Resource
    private IBlogService blogService;
    @Resource
    private AgentClient agentClient;
    @Resource
    private IAiTaskService aiTaskService;

    /** 同步：给一篇笔记生成摘要 */
    @GetMapping("/summary/{blogId}")
    public Result summary(@PathVariable("blogId") Long blogId) {
        Blog blog = blogService.getById(blogId);
        if (blog == null) {
            return Result.fail("笔记不存在");
        }

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("title", blog.getTitle() == null ? "" : blog.getTitle());
        params.put("content", blog.getContent() == null ? "" : blog.getContent());

        return Result.ok(agentClient.runSkill("blog_summary", params));
    }

    /** 异步：提交探店笔记生成任务，立即返回 taskId */
    @PostMapping("/blog-generate")
    public Result blogGenerate(@RequestBody Map<String, Object> request) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        return aiTaskService.submitBlogGenerate(user.getId(), request);
    }

    /** 查询任务状态与结果 */
    @GetMapping("/task/{id}")
    public Result task(@PathVariable("id") Long id) {
        UserDTO user = UserHolder.getUser();
        AiTask task = aiTaskService.getById(id);
        if (task == null) {
            return Result.fail("任务不存在");
        }
        if (user == null || !task.getUserId().equals(user.getId())) {
            return Result.fail("无权查看该任务");
        }
        return Result.ok(task);
    }
}
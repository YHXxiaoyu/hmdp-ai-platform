package com.hmdp.controller;

import cn.hutool.core.util.StrUtil;
import com.hmdp.client.AgentClient;
import com.hmdp.common.Result;
import com.hmdp.common.context.UserHolder;
import com.hmdp.domain.dto.AiChatRequestDTO;
import com.hmdp.domain.dto.UserDTO;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * 智能客服入口。
 *
 * 三件事：
 * 1. 会话归属：threadId 统一加上用户 id 前缀，
 *    别人猜不到，也就不可能读到你的聊天记录（Python 侧不做权限判断）。
 * 2. 鉴权：/ai/** 走 LoginInterceptor，未登录直接被挡。
 * 3. 透传：SSE 从 Python 流到浏览器，Java 只做转发。
 *
 * 注意：这个接口声明了 text/event-stream，不能复用全局异常处理
 * （全局 handler 返回 JSON，内容协商会失败，前端只能收到空响应）。
 * 所以参数校验放在这里手动做，错误也通过 SSE 的 error 事件推给前端。
 */
@Slf4j
@RestController
@RequestMapping("/ai/chat")
public class AiChatController {

    @Resource
    private AgentClient agentClient;

    /** 流式对话：event=message 是增量文本，event=done 结束，event=error 异常 */
    @PostMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> chat(@RequestBody AiChatRequestDTO request) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return errorEvent("请先登录");
        }

        String invalid = validate(request);
        if (invalid != null) {
            log.warn("AI 对话参数不合法: {}, userId={}", invalid, user.getId());
            return errorEvent(invalid);
        }

        String threadId = scopedThreadId(user.getId(), request.getThreadId());
        log.info("AI 对话开始: userId={}, threadId={}, shopId={}",
                user.getId(), threadId, request.getShopId());
        return agentClient.chatStream(threadId, request.getMessage(), request.getShopId());
    }

    /** 拉历史消息，用于刷新页面后恢复对话 */
    @GetMapping("/history/{threadId}")
    public Result history(@PathVariable("threadId") String threadId) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Result.fail("请先登录");
        }
        String scoped = scopedThreadId(user.getId(), threadId);
        log.info("读取 AI 历史: userId={}, threadId={}", user.getId(), scoped);
        List<Map<String, Object>> messages = agentClient.chatHistory(scoped);
        return Result.ok(messages);
    }

    // 改成
    /**
     * 请求体不是合法 JSON 时，直接往响应里写一条 SSE 事件。
     *
     * 为什么返回 void、手动写：
     * @ExceptionHandler 没有 produces 条件，不会启用 ReactiveTypeHandler，
     * 返回 Flux 会找不到能写事件流的转换器，最后变成空响应。
     * 直接写字符串是唯一不依赖内容协商的方式。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public void handleBadJson(HttpMessageNotReadableException e, HttpServletResponse response) throws IOException {
        log.warn("AI 对话请求体不是合法 JSON: {}", e.getMessage());
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("text/event-stream;charset=UTF-8");
        response.getWriter().write("event:error\ndata:请求体不是合法的 JSON\n\n");
        response.getWriter().flush();
    }

    /** 手动校验：规则和 AiChatRequestDTO 上的注解保持一致 */
    private String validate(AiChatRequestDTO request) {
        if (request == null) {
            return "请求不能为空";
        }
        if (StrUtil.isBlank(request.getThreadId())) {
            return "threadId 不能为空";
        }
        if (request.getThreadId().length() > 64) {
            return "threadId 太长";
        }
        if (StrUtil.isBlank(request.getMessage())) {
            return "消息不能为空";
        }
        if (request.getMessage().length() > 1000) {
            return "消息太长";
        }
        return null;
    }

    private Flux<ServerSentEvent<String>> errorEvent(String message) {
        return Flux.just(ServerSentEvent.<String>builder(message).event("error").build());
    }

    /**
     * 给 threadId 加用户前缀。
     * Python 那边无状态、不鉴权，隔离完全靠这里：
     * 用户 A 的 "1001" 和用户 B 的 "1001" 是两个不同的 thread。
     */
    private String scopedThreadId(Long userId, String threadId) {
        return userId + ":" + threadId;
    }
}
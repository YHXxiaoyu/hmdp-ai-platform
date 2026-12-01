package com.hmdp.controller;

import com.hmdp.client.AgentClient;
import com.hmdp.common.Result;
import com.hmdp.common.context.UserHolder;
import com.hmdp.domain.dto.AiChatRequestDTO;
import com.hmdp.domain.dto.UserDTO;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;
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
 */
@Slf4j
@RestController
@RequestMapping("/ai/chat")
public class AiChatController {

    @Resource
    private AgentClient agentClient;

    /** 流式对话：event=message 是增量文本，event=done 结束，event=error 异常 */
    @PostMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> chat(@Valid @RequestBody AiChatRequestDTO request) {
        UserDTO user = UserHolder.getUser();
        if (user == null) {
            return Flux.just(ServerSentEvent.<String>builder("请先登录").event("error").build());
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

    /**
     * 给 threadId 加用户前缀。
     * Python 那边无状态、不鉴权，隔离完全靠这里：
     * 用户 A 的 "1001" 和用户 B 的 "1001" 是两个不同的 thread。
     */
    private String scopedThreadId(Long userId, String threadId) {
        return userId + ":" + threadId;
    }
}
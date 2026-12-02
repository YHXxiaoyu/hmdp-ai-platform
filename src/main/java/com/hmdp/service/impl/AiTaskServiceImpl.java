package com.hmdp.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.common.Result;
import com.hmdp.config.RabbitMqConfig;
import com.hmdp.domain.po.AiTask;
import com.hmdp.domain.po.Shop;
import com.hmdp.mapper.AiTaskMapper;
import com.hmdp.service.IAiTaskService;
import com.hmdp.service.IShopService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import com.hmdp.config.TraceIdFilter;
import org.slf4j.MDC;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * AI 任务：建任务 → 发 MQ → 等结果回写。
 */
@Service
@Slf4j
public class AiTaskServiceImpl extends ServiceImpl<AiTaskMapper, AiTask> implements IAiTaskService {

    private static final String SKILL_BLOG_GENERATE = "blog_generate";

    @Resource
    private RabbitTemplate rabbitTemplate;
    @Resource
    private IShopService shopService;

    @Override
    public Result submitBlogGenerate(Long userId, Map<String, Object> request) {
        Long shopId = parseLong(request.get("shopId"));
        if (shopId == null) {
            return Result.fail("缺少参数: shopId");
        }
        Shop shop = shopService.getById(shopId);
        if (shop == null) {
            return Result.fail("店铺不存在");
        }

        // 关键词数组拼成 "闺蜜、下午茶"，技能模板里直接替换
        String keywords = request.get("keywords") instanceof List<?> list
                ? String.join("、", list.stream().map(String::valueOf).toList())
                : String.valueOf(request.getOrDefault("keywords", ""));
        String tone = String.valueOf(request.getOrDefault("tone", "活泼"));

        AiTask task = new AiTask();
        task.setUserId(userId);
        task.setSkillCode(SKILL_BLOG_GENERATE);
        task.setBizType("shop");
        task.setBizId(shopId);
        task.setStatus(0);
        task.setRequestJson(JSONUtil.toJsonStr(request));
        save(task);

        // 发给 Python：params 里已经带齐技能需要的一切，Python 不查业务库
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("shop_name", shop.getName());
        params.put("keywords", keywords);
        params.put("tone", tone);

        String messageId = UUID.randomUUID().toString();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messageId", messageId);
        payload.put("taskId", task.getId());
        payload.put("skillCode", SKILL_BLOG_GENERATE);
        payload.put("userId", userId);
        payload.put("params", params);

        // 改成
        String traceId = MDC.get(TraceIdFilter.MDC_KEY);
        if (traceId != null && !traceId.isEmpty()) {
            // 消息体里带一份，header 里再带一份：
            // Python 优先读 header，读不到再读 body，双保险
            payload.put("traceId", traceId);
        }

        rabbitTemplate.convertAndSend(
                RabbitMqConfig.AI_SKILL_EXCHANGE,
                "ai.skill." + SKILL_BLOG_GENERATE,
                payload,
                message -> {
                    if (traceId != null && !traceId.isEmpty()) {
                        message.getMessageProperties().setHeader(TraceIdFilter.HEADER, traceId);
                    }
                    return message;
                },
                new CorrelationData(messageId));

        task.setStatus(1);
        updateById(task);

        log.info("已提交 AI 任务 taskId={}, messageId={}, shop={}", task.getId(), messageId, shop.getName());
        return Result.ok(task.getId());
    }

    @Override
    public void complete(Long taskId, String status, String resultText, String error) {
        AiTask task = new AiTask();
        task.setId(taskId);
        task.setStatus("failed".equals(status) ? 3 : 2);
        task.setResultText(resultText);
        // 数据库列 512，超长截断，避免写库失败
        task.setErrorMsg(error == null ? null : error.substring(0, Math.min(error.length(), 500)));
        updateById(task);
        log.info("AI 任务完成 taskId={}, status={}", taskId, status);
    }

    private Long parseLong(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.common.Result;
import com.hmdp.domain.po.AiTask;

import java.util.Map;

public interface IAiTaskService extends IService<AiTask> {

    /** 创建生成任务并投递 MQ，返回 taskId */
    Result submitBlogGenerate(Long userId, Map<String, Object> request);

    /** MQ 结果回来后更新任务状态 */
    void complete(Long taskId, String status, String resultText, String error);
}
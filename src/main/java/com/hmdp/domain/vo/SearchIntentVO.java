package com.hmdp.domain.vo;

import lombok.Data;

/**
 * LLM 解析出来的搜索条件，字段可为空。
 */
@Data
public class SearchIntentVO {

    private String keyword;

    private String typeName;

    /** 人均预算上限（元） */
    private Integer maxAvgPrice;

    /** 最低评分（0-5） */
    private Double minScore;

    /** 一句话解释 */
    private String explain;
}

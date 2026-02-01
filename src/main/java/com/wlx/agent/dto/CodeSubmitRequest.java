package com.wlx.agent.dto;

import lombok.Data;

/**
 * 代码提交请求
 */
@Data
public class CodeSubmitRequest {

    /**
     * 题目ID
     */
    private Long questionId;

    /**
     * 题目标题
     */
    private String title;

    /**
     * 题目内容
     */
    private String content;

    /**
     * 题目答案（标准答案）
     */
    private String answer;

    /**
     * 判题用例（json 数组）
     */
    private String judgeCase;

    /**
     * 判题配置（json 对象）
     */
    private String judgeConfig;

    /**
     * 用户提交的代码
     */
    private String userCode;

    /**
     * 编程语言
     */
    private String language;

    /**
     * 用户ID（用于对话记忆）
     */
    private String userId;
}

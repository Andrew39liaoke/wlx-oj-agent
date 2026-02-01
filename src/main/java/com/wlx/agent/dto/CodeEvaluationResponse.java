package com.wlx.agent.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 代码评估响应
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CodeEvaluationResponse {

    /**
     * 是否通过
     */
    private Boolean passed;

    /**
     * 正确性评估
     */
    private CorrectnessEvaluation correctness;

    /**
     * 代码质量评估
     */
    private QualityEvaluation quality;

    /**
     * 性能评估
     */
    private PerformanceEvaluation performance;

    /**
     * 安全性评估
     */
    private SecurityEvaluation security;

    /**
     * 综合建议
     */
    private String overallSuggestion;

    /**
     * 正确性评估详情
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CorrectnessEvaluation {
        /**
         * 是否正确
         */
        private Boolean isCorrect;

        /**
         * 通过的测试用例数
         */
        private Integer passedCases;

        /**
         * 总测试用例数
         */
        private Integer totalCases;

        /**
         * 错误信息
         */
        private String errorMessage;

        /**
         * 详细分析
         */
        private String analysis;
    }

    /**
     * 代码质量评估详情
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QualityEvaluation {
        /**
         * 质量评分（0-100）
         */
        private Integer score;

        /**
         * 可读性评价
         */
        private String readability;

        /**
         * 命名规范评价
         */
        private String naming;

        /**
         * 代码结构评价
         */
        private String structure;

        /**
         * 改进建议
         */
        private String suggestions;
    }

    /**
     * 性能评估详情
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PerformanceEvaluation {
        /**
         * 时间复杂度
         */
        private String timeComplexity;

        /**
         * 空间复杂度
         */
        private String spaceComplexity;

        /**
         * 性能分析
         */
        private String analysis;

        /**
         * 优化建议
         */
        private String optimizationSuggestions;
    }

    /**
     * 安全性评估详情
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SecurityEvaluation {
        /**
         * 是否存在安全问题
         */
        private Boolean hasIssues;

        /**
         * 安全问题列表
         */
        private String issues;

        /**
         * 安全建议
         */
        private String suggestions;
    }
}

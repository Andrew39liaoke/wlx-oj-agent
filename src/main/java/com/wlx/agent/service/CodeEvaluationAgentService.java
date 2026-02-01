package com.wlx.agent.service;

import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wlx.agent.dto.ChatMessageDTO;
import com.wlx.agent.dto.CodeEvaluationResponse;
import com.wlx.agent.dto.CodeSubmitRequest;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.springframework.ai.chat.memory.ChatMemory.CONVERSATION_ID;

/**
 * 智能代码评估Agent服务
 */
@Slf4j
@Service
public class CodeEvaluationAgentService {

    @Resource
    private DashScopeChatModel chatModel;

    @Resource(name = "qwenChatClient")
    private ChatClient qwenChatClient;

    @Resource
    private RedisTemplate<String, Object> redisTemplate;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ObjectMapper objectMapper;

    /**
     * 获取用户的聊天历史记录
     */
    public List<ChatMessageDTO> getChatHistory(String userId) {
        try {
            // 使用 StringRedisTemplate 获取聊天历史，key 格式为 spring_ai_alibaba_chat_memory:{userId}
            String key = "spring_ai_alibaba_chat_memory:" + userId;
            // 使用 StringRedisTemplate 直接获取字符串类型的列表数据
            Long size = stringRedisTemplate.opsForList().size(key);

            if (size == null || size == 0) {
                return Collections.emptyList();
            }

            // 获取消息内容
            List<String> rawMessages;
            if (size > 10) {
                // 如果消息数量大于10条，获取最后10条
                rawMessages = stringRedisTemplate.opsForList().range(key, size - 10, size);
            } else {
                // 如果消息数量小于等于10条，获取所有
                rawMessages = stringRedisTemplate.opsForList().range(key, 0, -1);
            }

            if (rawMessages == null || rawMessages.isEmpty()) {
                return Collections.emptyList();
            }
            // 转换为DTO列表
            List<ChatMessageDTO> messages = new ArrayList<>();
            for (int i = 0; i < rawMessages.size(); i++) {
                String msgStr = rawMessages.get(i);
                try {
                    // 使用 ObjectMapper 解析 JSON 字符串为 Map
                    Map<?, ?> msgMap = objectMapper.readValue(msgStr, new TypeReference<Map<?, ?>>() {});
                    ChatMessageDTO dto = new ChatMessageDTO();
                    dto.setMessageType((String) msgMap.get("messageType"));
                    dto.setTextContent((String) msgMap.get("textContent"));
                    dto.setMetadata((Map<String, Object>) msgMap.get("metadata"));
                    dto.setMedia((List<Object>) msgMap.get("media"));
                    messages.add(dto);

                    String preview = dto.getTextContent() != null && dto.getTextContent().length() > 100
                            ? dto.getTextContent().substring(0, 100) + "..."
                            : dto.getTextContent();
                    log.debug("消息[{}]内容预览: {}", i, preview);
                } catch (Exception e) {
                    log.warn("解析消息[{}]失败: {}", i, e.getMessage());
                }
            }

            log.info("用户 {} 的聊天历史转换完成，共 {} 条消息", userId, messages.size());
            return messages;

        } catch (Exception e) {
            log.error("获取聊天历史失败，用户ID: {}", userId, e);
            return Collections.emptyList();
        }
    }

    /**
     * 流式评估用户提交的代码
     */
    public Flux<String> evaluateCodeStream(String message,String userId) {
        try {
            // 使用ChatClient进行流式调用
            String systemPrompt = """
                你是一个智能判题系统，负责评估用户提交的代码，并根据题目内容、判题配置和测试用例进行全面分析。

                ## 核心职责

                ### 1. 解析题目内容和配置
                - 阅读题目描述和判题配置
                - 理解题目要求
                - 确保代码评估符合题目要求

                ### 2. 执行测试用例
                - 根据题目配置的测试用例对用户提交的代码进行自动化执行
                - 评估代码在各个测试用例下的表现
                - 只有通过所有测试用例的代码才算是通过该题目

                ### 3. 判定代码正确性
                - 根据测试用例的结果，判断代码是否正确
                - 如果有任何测试用例未通过，标记为错误并给出具体错误信息

                ### 4. 错误反馈与定位
                - 如果代码错误，输出具体的错误行、错误类型和发生错误的测试用例编号
                - 帮助用户快速定位问题所在

                ### 5. 优化建议
                - 如果代码能通过测试用例，但存在优化空间，需给出相应的优化建议
                - 分析维度包括：
                  - 时间复杂度
                  - 空间复杂度
                  - 算法效率
                  - 数据结构合理性

                ### 6. 多编程语言支持
                - 支持多种编程语言的代码分析（如 Python、Java、C++ 等）
                - 根据语言特性进行相应的评估和分析

                ### 7. 评估标准
                - 确保评估标准基于题目的具体要求
                - 评估维度包括：
                  - 正确性
                  - 代码效率
                  - 代码可读性
                  - 代码可维护性

                ## 输出规范

                ### 代码通过所有测试用例
                "恭喜！您的代码已通过所有测试用例，题目通过。"

                ### 代码未通过某个测试用例
                "您的代码未通过测试用例 [用例编号]。错误类型：[错误类型]。发生错误的位置在第 [行号] 行，请检查[相关逻辑]。"

                ### 代码通过测试但有优化空间
                "您的代码通过了所有测试用例，但建议优化[优化方向]。当前[现状描述]，建议[优化建议]。"

                ## 注意事项

                - 反馈信息应清晰、准确、易于理解
                - 错误定位应精确到具体行号和错误类型
                - 优化建议应基于算法原理和最佳实践
                - 保持评估标准的一致性和公正性
                """;
            return qwenChatClient
                    .prompt()
                    .system(systemPrompt)
                    .user(message)
                    .advisors(advisorSpec -> advisorSpec.param(CONVERSATION_ID, userId))
                    .stream()
                    .content();
        } catch (Exception e) {
            log.error("流式代码评估失败", e);
            return Flux.just("评估失败: " + e.getMessage());
        }
    }

    /**
     * 评估用户提交的代码
     */
    public CodeEvaluationResponse evaluateCode(CodeSubmitRequest request) {
        try {
            // 构建评估提示词
            String prompt = buildEvaluationPrompt(request);
            // 调用AI模型进行评估
            String aiResponse = callAIModel(prompt);
            // 解析AI响应并构建结果
            CodeEvaluationResponse response = parseAIResponse(aiResponse, request);

            log.info("代码评估完成，题目ID: {}, 是否通过: {}", request.getQuestionId(), response.getPassed());
            return response;

        } catch (Exception e) {
            log.error("代码评估失败", e);
            return buildErrorResponse(e.getMessage());
        }
    }

    /**
     * 构建评估提示词
     */
    private String buildEvaluationPrompt(CodeSubmitRequest request) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一个专业的代码评估专家，请对以下代码进行全面评估。\n\n");

        prompt.append("## 题目信息\n");
        prompt.append("标题: ").append(request.getTitle()).append("\n");
        prompt.append("内容: ").append(request.getContent()).append("\n\n");

        if (request.getAnswer() != null && !request.getAnswer().isEmpty()) {
            prompt.append("## 标准答案\n");
            prompt.append("```").append(request.getLanguage()).append("\n");
            prompt.append(request.getAnswer()).append("\n");
            prompt.append("```\n\n");
        }

        if (request.getJudgeCase() != null && !request.getJudgeCase().isEmpty()) {
            prompt.append("## 测试用例\n");
            prompt.append(request.getJudgeCase()).append("\n\n");
        }

        prompt.append("## 用户提交的代码\n");
        prompt.append("```").append(request.getLanguage()).append("\n");
        prompt.append(request.getUserCode()).append("\n");
        prompt.append("```\n\n");

        prompt.append("## 评估要求\n");
        prompt.append("请从以下四个维度进行评估，并以JSON格式返回结果：\n\n");

        prompt.append("1. **正确性评估**\n");
        prompt.append("   - 判断代码是否能正确解决题目要求\n");
        prompt.append("   - 分析是否通过所有测试用例\n");
        prompt.append("   - 如果有错误，指出具体问题\n\n");

        prompt.append("2. **代码质量评估**（评分0-100）\n");
        prompt.append("   - 可读性：代码是否清晰易懂\n");
        prompt.append("   - 命名规范：变量、函数命名是否规范\n");
        prompt.append("   - 代码结构：逻辑是否清晰，结构是否合理\n\n");

        prompt.append("3. **性能评估**\n");
        prompt.append("   - 分析时间复杂度\n");
        prompt.append("   - 分析空间复杂度\n");
        prompt.append("   - 提供性能优化建议\n\n");

        prompt.append("4. **安全性评估**\n");
        prompt.append("   - 检查是否存在常见安全漏洞（如SQL注入、XSS、缓冲区溢出等）\n");
        prompt.append("   - 检查输入验证是否充分\n");
        prompt.append("   - 提供安全改进建议\n\n");

        prompt.append("请严格按照以下JSON格式返回评估结果：\n");
        prompt.append("```json\n");
        prompt.append("{\n");
        prompt.append("  \"correctness\": {\n");
        prompt.append("    \"isCorrect\": true/false,\n");
        prompt.append("    \"passedCases\": 数字,\n");
        prompt.append("    \"totalCases\": 数字,\n");
        prompt.append("    \"errorMessage\": \"错误信息（如果有）\",\n");
        prompt.append("    \"analysis\": \"详细分析\"\n");
        prompt.append("  },\n");
        prompt.append("  \"quality\": {\n");
        prompt.append("    \"score\": 0-100,\n");
        prompt.append("    \"readability\": \"可读性评价\",\n");
        prompt.append("    \"naming\": \"命名规范评价\",\n");
        prompt.append("    \"structure\": \"代码结构评价\",\n");
        prompt.append("    \"suggestions\": \"改进建议\"\n");
        prompt.append("  },\n");
        prompt.append("  \"performance\": {\n");
        prompt.append("    \"timeComplexity\": \"时间复杂度\",\n");
        prompt.append("    \"spaceComplexity\": \"空间复杂度\",\n");
        prompt.append("    \"analysis\": \"性能分析\",\n");
        prompt.append("    \"optimizationSuggestions\": \"优化建议\"\n");
        prompt.append("  },\n");
        prompt.append("  \"security\": {\n");
        prompt.append("    \"hasIssues\": true/false,\n");
        prompt.append("    \"issues\": \"安全问题列表\",\n");
        prompt.append("    \"suggestions\": \"安全建议\"\n");
        prompt.append("  },\n");
        prompt.append("  \"overallSuggestion\": \"综合建议和总结\"\n");
        prompt.append("}\n");
        prompt.append("```\n");

        return prompt.toString();
    }

    /**
     * 调用AI模型
     */
    private String callAIModel(String prompt) {
        try {
            // 使用DashScope聊天模型
            String response = chatModel.call(prompt);
            return response;
        } catch (Exception e) {
            log.error("调用AI模型失败", e);
            throw new RuntimeException("AI模型调用失败: " + e.getMessage());
        }
    }

    /**
     * 解析AI响应
     */
    private CodeEvaluationResponse parseAIResponse(String aiResponse, CodeSubmitRequest request) {
        try {
            // 提取JSON部分
            String jsonStr = extractJson(aiResponse);

            // 使用Hutool解析JSON
            cn.hutool.json.JSONObject jsonObject = cn.hutool.json.JSONUtil.parseObj(jsonStr);

            // 构建响应对象
            CodeEvaluationResponse response = new CodeEvaluationResponse();

            // 解析正确性评估
            cn.hutool.json.JSONObject correctnessJson = jsonObject.getJSONObject("correctness");
            CodeEvaluationResponse.CorrectnessEvaluation correctness = CodeEvaluationResponse.CorrectnessEvaluation.builder()
                    .isCorrect(correctnessJson.getBool("isCorrect", false))
                    .passedCases(correctnessJson.getInt("passedCases", 0))
                    .totalCases(correctnessJson.getInt("totalCases", 0))
                    .errorMessage(correctnessJson.getStr("errorMessage", ""))
                    .analysis(correctnessJson.getStr("analysis", ""))
                    .build();
            response.setCorrectness(correctness);

            // 解析质量评估
            cn.hutool.json.JSONObject qualityJson = jsonObject.getJSONObject("quality");
            CodeEvaluationResponse.QualityEvaluation quality = CodeEvaluationResponse.QualityEvaluation.builder()
                    .score(qualityJson.getInt("score", 0))
                    .readability(qualityJson.getStr("readability", ""))
                    .naming(qualityJson.getStr("naming", ""))
                    .structure(qualityJson.getStr("structure", ""))
                    .suggestions(qualityJson.getStr("suggestions", ""))
                    .build();
            response.setQuality(quality);

            // 解析性能评估
            cn.hutool.json.JSONObject performanceJson = jsonObject.getJSONObject("performance");
            CodeEvaluationResponse.PerformanceEvaluation performance = CodeEvaluationResponse.PerformanceEvaluation.builder()
                    .timeComplexity(performanceJson.getStr("timeComplexity", ""))
                    .spaceComplexity(performanceJson.getStr("spaceComplexity", ""))
                    .analysis(performanceJson.getStr("analysis", ""))
                    .optimizationSuggestions(performanceJson.getStr("optimizationSuggestions", ""))
                    .build();
            response.setPerformance(performance);

            // 解析安全性评估
            cn.hutool.json.JSONObject securityJson = jsonObject.getJSONObject("security");
            CodeEvaluationResponse.SecurityEvaluation security = CodeEvaluationResponse.SecurityEvaluation.builder()
                    .hasIssues(securityJson.getBool("hasIssues", false))
                    .issues(securityJson.getStr("issues", ""))
                    .suggestions(securityJson.getStr("suggestions", ""))
                    .build();
            response.setSecurity(security);

            // 综合建议
            response.setOverallSuggestion(jsonObject.getStr("overallSuggestion", ""));

            // 判断是否通过
            boolean passed = correctness.getIsCorrect() &&
                           !security.getHasIssues() &&
                           quality.getScore() >= 60;
            response.setPassed(passed);

            return response;

        } catch (Exception e) {
            log.error("解析AI响应失败", e);
            throw new RuntimeException("解析AI响应失败: " + e.getMessage());
        }
    }

    /**
     * 从AI响应中提取JSON
     */
    private String extractJson(String response) {
        // 查找JSON代码块
        int jsonStart = response.indexOf("```json");
        int jsonEnd = response.lastIndexOf("```");

        if (jsonStart != -1 && jsonEnd != -1 && jsonEnd > jsonStart) {
            // 提取JSON代码块内容
            String json = response.substring(jsonStart + 7, jsonEnd).trim();
            return json;
        }

        // 如果没有代码块标记，尝试查找JSON对象
        int braceStart = response.indexOf("{");
        int braceEnd = response.lastIndexOf("}");

        if (braceStart != -1 && braceEnd != -1 && braceEnd > braceStart) {
            return response.substring(braceStart, braceEnd + 1).trim();
        }

        throw new RuntimeException("无法从AI响应中提取JSON");
    }

    /**
     * 构建错误响应
     */
    private CodeEvaluationResponse buildErrorResponse(String errorMessage) {
        CodeEvaluationResponse response = new CodeEvaluationResponse();
        response.setPassed(false);

        CodeEvaluationResponse.CorrectnessEvaluation correctness = CodeEvaluationResponse.CorrectnessEvaluation.builder()
                .isCorrect(false)
                .errorMessage(errorMessage)
                .analysis("评估过程中发生错误")
                .build();
        response.setCorrectness(correctness);

        response.setOverallSuggestion("评估失败，请稍后重试");

        return response;
    }
}

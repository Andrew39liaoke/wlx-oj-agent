package com.wlx.agent.controller;

import com.wlx.agent.dto.ChatMessageDTO;
import com.wlx.agent.service.CodeEvaluationAgentService;
import com.wlx.agent.dto.CodeEvaluationResponse;
import com.wlx.agent.dto.MessageRequest;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.List;

import static org.springframework.ai.chat.memory.ChatMemory.CONVERSATION_ID;

/**
 * 代码评估Controller
 */
@Slf4j
@CrossOrigin
@RestController
@RequestMapping("/")
public class CodeEvaluationController {

    @Autowired
    private CodeEvaluationAgentService codeEvaluationAgentService;

    @Resource(name = "qwenChatClient")
    private ChatClient qwenChatClient;
    /**
     * 提交代码进行评估（流式返回）- POST版本，使用 @RequestBody 接收 JSON
     * 请求示例：
     * POST http://localhost:8088/evaluate
     * Content-Type: application/json
     * {
     *   "userCode": "你的代码内容",
     *   "userId": "user001"
     * }
     */
    @PostMapping(value = "/evaluate")
    public Flux<String> evaluateCodePost(@RequestBody MessageRequest messageRequest) {
        String message = messageRequest.getMsg();
        String userId = messageRequest.getUserId();

        log.info("收到代码评估请求（POST），用户ID: {}", userId);
        // 参数校验
        if (message == null || message.trim().isEmpty()) {
            return Flux.just("错误：代码不能为空");
        }
        // 调用服务进行流式评估
        return codeEvaluationAgentService.evaluateCodeStream(message, userId);
    }

    /**
     * 获取用户的聊天历史记录
     */
    @GetMapping("/chat/history")
    public List<ChatMessageDTO> getChatHistory(@RequestParam String userId) {
        log.info("获取用户聊天历史，用户ID: {}", userId);
        return codeEvaluationAgentService.getChatHistory(userId);
    }

    /**
     * 健康检查接口
     * http://localhost:8088/health?msg=早上空腹喝温水对身体有什么好处&userId=user002
     * http://localhost:8088/health?msg=如何提高睡眠质量&userId=user002
     * http://localhost:8088/health?msg=每天运动30分钟有什么效果&userId=user002
     */
    @GetMapping("/cal")
    public String health(String msg,String userId) {
        return qwenChatClient
                .prompt()
                .system("你是一个算术助手，其他方面问题不进行回答")
                .user(msg)
                .advisors(advisorSpec -> advisorSpec.param(CONVERSATION_ID, userId))
                .call()
                .content();
    }

    /**
     * 构建参数校验错误响应
     */
    private CodeEvaluationResponse buildValidationErrorResponse(String message) {
        CodeEvaluationResponse response = new CodeEvaluationResponse();
        response.setPassed(false);

        CodeEvaluationResponse.CorrectnessEvaluation correctness = CodeEvaluationResponse.CorrectnessEvaluation.builder()
                .isCorrect(false)
                .errorMessage(message)
                .analysis("参数校验失败")
                .build();
        response.setCorrectness(correctness);

        response.setOverallSuggestion("请检查提交的参数");

        return response;
    }
}

package io.github.challamani.agents;

import io.github.challamani.agents.basics.BasicAgent;
import io.github.challamani.agents.memory.ContextAgentRegistry;
import io.github.challamani.agents.memory.MemoryAgent;
import io.github.challamani.agents.orchestration.AgentRouter;
import io.github.challamani.agents.orchestration.ArticlePipeline;
import io.github.challamani.agents.tools.SupportAgent;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class AgentController {

    private final BasicAgent basic;
    private final SupportAgent support;
    private final MemoryAgent memory;
    private final ContextAgentRegistry context;
    private final ArticlePipeline articles;
    private final AgentRouter router;

    public AgentController(BasicAgent basic, SupportAgent support, MemoryAgent memory,
                           ContextAgentRegistry context, ArticlePipeline articles, AgentRouter router) {
        this.basic = basic;
        this.support = support;
        this.memory = memory;
        this.context = context;
        this.articles = articles;
        this.router = router;
    }

    @PostMapping("/basic/chat")
    ChatResponse basic(@RequestBody ChatRequest req) {
        return new ChatResponse(null, basic.chat(req.message()));
    }

    @PostMapping("/tools/chat")
    ChatResponse tools(@RequestBody ChatRequest req) {
        return new ChatResponse(null, support.chat(req.message()));
    }

    @PostMapping("/memory/chat")
    ChatResponse memory(@RequestBody ChatRequest req) {
        String id = sessionOrNew(req);
        return new ChatResponse(id, memory.chat(id, req.message()));
    }

    @PostMapping("/context/chat")
    ChatResponse context(@RequestBody ChatRequest req) {
        String id = sessionOrNew(req);
        return new ChatResponse(id, context.session(id).agent().chat(req.message()));
    }

    @PostMapping("/orchestrator/article")
    ArticlePipeline.Result article(@RequestBody ChatRequest req) {
        return articles.run(req.message());
    }

    @PostMapping("/orchestrator/chat")
    AgentRouter.Routed routed(@RequestBody ChatRequest req) {
        return router.handle(req.message());
    }

    private static String sessionOrNew(ChatRequest req) {
        return req.sessionId() == null || req.sessionId().isBlank() ? UUID.randomUUID().toString() : req.sessionId();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    Map<String, String> badRequest(IllegalArgumentException e) {
        return Map.of("error", e.getMessage());
    }
}

package io.github.challamani.agents;

import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import io.github.challamani.agents.basics.BasicAgent;
import io.github.challamani.agents.memory.ContextAgentRegistry;
import io.github.challamani.agents.memory.FileChatMemoryStore;
import io.github.challamani.agents.memory.MemoryAgent;
import io.github.challamani.agents.orchestration.AgentRouter;
import io.github.challamani.agents.orchestration.ArticlePipeline;
import io.github.challamani.agents.orchestration.KnowledgeBaseTools;
import io.github.challamani.agents.orchestration.PlannerAgent;
import io.github.challamani.agents.orchestration.ResearchAgent;
import io.github.challamani.agents.orchestration.ReviewerAgent;
import io.github.challamani.agents.orchestration.RouterAgent;
import io.github.challamani.agents.orchestration.WriterAgent;
import io.github.challamani.agents.tools.OrderTools;
import io.github.challamani.agents.tools.SupportAgent;
import java.nio.file.Path;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires every agent. Reading this file top to bottom mirrors the chapters of the guide. */
@Configuration
public class AgentsConfig {

    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }

    // Chapter 2
    @Bean
    BasicAgent basicAgent(ChatModel model) {
        return AiServices.create(BasicAgent.class, model);
    }

    // Chapter 3
    @Bean
    SupportAgent supportAgent(ChatModel model, OrderTools tools) {
        return AiServices.builder(SupportAgent.class).chatModel(model).tools(tools).build();
    }

    // Chapter 4
    @Bean
    ChatMemoryStore chatMemoryStore(@Value("${app.memory.store-dir}") String dir) {
        return new FileChatMemoryStore(Path.of(dir));
    }

    @Bean
    MemoryAgent memoryAgent(ChatModel model, ChatMemoryStore store, @Value("${app.memory.window-size}") int window) {
        return AiServices.builder(MemoryAgent.class)
                .chatModel(model)
                .chatMemoryProvider(id -> MessageWindowChatMemory.builder()
                        .id(id)
                        .maxMessages(window)
                        .chatMemoryStore(store)
                        .build())
                .build();
    }

    // Chapter 5
    @Bean
    ContextAgentRegistry contextAgents(
            ChatModel model,
            @Value("${app.memory.summary-trigger}") int trigger,
            @Value("${app.memory.summary-keep-recent}") int keepRecent) {
        return new ContextAgentRegistry(model, trigger, keepRecent);
    }

    // Chapter 6
    @Bean
    ArticlePipeline articlePipeline(
            ChatModel model, KnowledgeBaseTools kb, @Value("${app.orchestration.max-revisions}") int maxRevisions) {
        return new ArticlePipeline(
                AiServices.create(PlannerAgent.class, model),
                AiServices.builder(ResearchAgent.class).chatModel(model).tools(kb).build(),
                AiServices.create(WriterAgent.class, model),
                AiServices.create(ReviewerAgent.class, model),
                maxRevisions);
    }

    @Bean
    AgentRouter agentRouter(ChatModel model, SupportAgent support, ArticlePipeline articles, BasicAgent basic) {
        return new AgentRouter(AiServices.create(RouterAgent.class, model), support, articles, basic);
    }
}

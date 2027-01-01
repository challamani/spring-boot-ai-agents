package io.github.challamani.agents.orchestration;

import io.github.challamani.agents.basics.BasicAgent;
import io.github.challamani.agents.tools.SupportAgent;

/** Router + dispatcher: classify once, then hand over to the right specialist. */
public class AgentRouter {

    public record Routed(Intent intent, String reply) {}

    private final RouterAgent router;
    private final SupportAgent support;
    private final ArticlePipeline articles;
    private final BasicAgent smallTalk;

    public AgentRouter(RouterAgent router, SupportAgent support, ArticlePipeline articles, BasicAgent smallTalk) {
        this.router = router;
        this.support = support;
        this.articles = articles;
        this.smallTalk = smallTalk;
    }

    public Routed handle(String message) {
        Intent intent = classify(message);
        String reply = switch (intent) {
            case ORDER_SUPPORT -> support.chat(message);
            case ARTICLE -> articles.run(message).draft();
            case SMALL_TALK -> smallTalk.chat(message);
        };
        return new Routed(intent, reply);
    }

    private Intent classify(String message) {
        try {
            Intent intent = router.classify(message);
            return intent == null ? Intent.SMALL_TALK : intent;
        } catch (RuntimeException e) {
            return Intent.SMALL_TALK; // safest fallback: a plain answer, no tools, no side effects
        }
    }
}

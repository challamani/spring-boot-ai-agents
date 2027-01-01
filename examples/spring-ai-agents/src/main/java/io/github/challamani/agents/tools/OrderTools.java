package io.github.challamani.agents.tools;

import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * Step 3: tools are plain Spring beans whose methods are annotated with {@link Tool}.
 * The description is what the model reads to decide WHEN to call the tool, so write it like documentation.
 */
@Component
public class OrderTools {

    private final Map<String, Order> orders = Map.of(
            "ORD-1001", new Order("ORD-1001", "Mechanical keyboard", "SHIPPED", "2 days"),
            "ORD-1002", new Order("ORD-1002", "USB-C dock", "PROCESSING", "5 days"),
            "ORD-1003", new Order("ORD-1003", "27-inch monitor", "DELIVERED", "-"));

    private final Clock clock;

    public OrderTools(Clock clock) {
        this.clock = clock;
    }

    @Tool(description = "Returns status and delivery estimate of one order. Order ids look like ORD-1001.")
    public String orderStatus(@ToolParam(description = "The order id, e.g. ORD-1001") String orderId) {
        Order order = orders.get(orderId == null ? "" : orderId.trim().toUpperCase());
        if (order == null) {
            // Tell the model what went wrong so it can recover instead of hallucinating.
            return "No order found with id '" + orderId + "'. Ask the customer to double check the id.";
        }
        return "Order %s (%s): status=%s, delivery estimate=%s"
                .formatted(order.id(), order.item(), order.status(), order.eta());
    }

    @Tool(description = "Lists the ids and items of all orders of the current customer.")
    public List<String> listOrders() {
        return orders.values().stream()
                .sorted(Comparator.comparing(Order::id))
                .map(o -> o.id() + " - " + o.item())
                .toList();
    }

    @Tool(description = "Returns the current date and time. Use it for any question about 'today' or 'now'.")
    public String currentTime() {
        return ZonedDateTime.now(clock).toString();
    }
}

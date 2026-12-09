import org.apache.shenyu.common.constant.Constants;
import org.apache.shenyu.common.dto.convert.rule.impl.ContextMappingRuleHandle;
import org.apache.shenyu.plugin.api.context.ShenyuContext;
import org.apache.shenyu.plugin.api.utils.RequestUrlUtils;
import org.apache.shenyu.plugin.context.path.ContextPathPlugin;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.lang.reflect.Method;
import java.net.URI;
import java.util.List;

/**
 * A context-path rule with contextPath=/api matches a selector condition, then the plugin
 * strips "/api" from "/apiary/users" without checking the path-segment boundary.
 */
public final class P07ContextPathBoundary {

    public static void main(String[] args) throws Exception {
        System.out.println("rule.handle = {\"contextPath\":\"/api\"}");
        for (String path : List.of("/api/users", "/apiary/users", "/apiv2/users")) {
            run(path);
        }
    }

    private static void run(final String path) throws Exception {
        ShenyuContext context = new ShenyuContext();
        context.setPath(path);
        context.setRpcType("http");
        context.setModule("divide-demo");

        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
        exchange.getAttributes().put(Constants.CONTEXT, context);

        ContextMappingRuleHandle handle = new ContextMappingRuleHandle();
        handle.setContextPath("/api");
        handle.setAddPrefixed(false);

        ContextPathPlugin plugin = new ContextPathPlugin();
        Method buildRealUri = ContextPathPlugin.class.getDeclaredMethod("buildRealURI",
                org.springframework.web.server.ServerWebExchange.class, ShenyuContext.class, ContextMappingRuleHandle.class);
        buildRealUri.setAccessible(true);
        buildRealUri.invoke(plugin, exchange, context, handle);

        String realUrl = context.getRealUrl();
        String target;
        try {
            URI uri = RequestUrlUtils.buildRequestUri(exchange, "http://127.0.0.1:8080");
            target = uri.toString();
        } catch (RuntimeException e) {
            target = "THROWS " + e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        System.out.printf("requestPath=%-14s realUrl=%-12s upstream=%s%n",
                path, "\"" + realUrl + "\"", target);
    }
}

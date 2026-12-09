import org.apache.shenyu.common.constant.Constants;
import org.apache.shenyu.plugin.api.context.ShenyuContext;
import org.apache.shenyu.plugin.logging.common.body.LoggingServerHttpResponse;
import org.apache.shenyu.plugin.logging.common.entity.ShenyuRequestLog;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;

import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.Set;

/**
 * LoggingServerHttpResponse#logResponse parses the response Content-Length without a guard.
 * The call happens inside doFinally(...), where Reactor drops (does not propagate) exceptions.
 */
public final class P10LoggingContentLength {

    public static void main(String[] args) throws Exception {
        for (String value : new String[]{"1234", "12x", "-", "10, 20"}) {
            run(value);
        }

        System.out.println();
        System.out.println("Reactor signal behaviour (same shape as appendResponse#doFinally):");
        try {
            Flux.just(1)
                    .doFinally(signal -> logResponseShape("12x"))
                    .blockLast();
            System.out.println("  doFinally raised + swallowed: blockLast() returned normally, no error to the caller");
        } catch (Throwable t) {
            System.out.println("  doFinally exception propagated: " + t.getClass().getName());
        }
    }

    private static void run(final String contentLength) throws Exception {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/demo").build());
        exchange.getResponse().getHeaders().set(HttpHeaders.CONTENT_LENGTH, contentLength);
        ShenyuContext context = new ShenyuContext();
        context.setStartDateTime(LocalDateTime.now());
        context.setModule("/demo");
        context.setRpcType("http");
        exchange.getAttributes().put(Constants.CONTEXT, context);

        ShenyuRequestLog logInfo = new ShenyuRequestLog();
        LoggingServerHttpResponse<ShenyuRequestLog> response = new LoggingServerHttpResponse<>(
                exchange.getResponse(), logInfo, null, false, Set.of(), "MD5");
        response.setExchange(exchange);

        Method logResponse = LoggingServerHttpResponse.class.getDeclaredMethod("logResponse", ShenyuContext.class, org.apache.shenyu.plugin.logging.common.body.BodyWriter.class);
        logResponse.setAccessible(true);
        try {
            logResponse.invoke(response, context, null);
            System.out.printf("Content-Length=%-8s -> logged, responseContentLength=%d%n",
                    "\"" + contentLength + "\"", logInfo.getResponseContentLength());
        } catch (java.lang.reflect.InvocationTargetException e) {
            System.out.printf("Content-Length=%-8s -> THROWS %s: %s  (log entry lost)%n",
                    "\"" + contentLength + "\"", e.getCause().getClass().getName(), e.getCause().getMessage());
        }
    }

    private static void logResponseShape(final String contentLength) {
        String parsed = String.valueOf((int) Math.min(Long.parseLong(contentLength), Integer.MAX_VALUE));
        System.out.println("  parsed=" + parsed);
    }
}

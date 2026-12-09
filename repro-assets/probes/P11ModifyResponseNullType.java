import org.apache.shenyu.common.constant.Constants;
import org.apache.shenyu.common.dto.convert.rule.impl.ModifyResponseRuleHandle;
import org.apache.shenyu.plugin.api.context.ShenyuContext;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.lang.reflect.Constructor;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * ModifyResponseDecorator treats an absent Content-Type as JSON, so a non-JSON upstream body with
 * no Content-Type is parsed as JSON and the request fails, while text/plain passes through.
 */
public final class P11ModifyResponseNullType {

    public static void main(String[] args) throws Exception {
        System.out.println("rule.handle = {\"addBodyKeys\":[{\"path\":\"$.extra\",\"type\":\"string\",\"value\":\"v\"}]}");
        run(null, "not-a-json-body");
        run(MediaType.TEXT_PLAIN, "not-a-json-body");
    }

    private static void run(final MediaType contentType, final String body) throws Exception {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/demo").build());
        if (contentType != null) {
            exchange.getResponse().getHeaders().setContentType(contentType);
        }
        ShenyuContext context = new ShenyuContext();
        context.setModule("/demo");
        context.setRpcType("http");
        context.setStartDateTime(java.time.LocalDateTime.now());
        exchange.getAttributes().put(Constants.CONTEXT, context);

        ModifyResponseRuleHandle handle = new ModifyResponseRuleHandle();
        org.apache.shenyu.common.dto.convert.rule.impl.ParamMappingRuleHandle.ParamMapInfo info =
                new org.apache.shenyu.common.dto.convert.rule.impl.ParamMappingRuleHandle.ParamMapInfo();
        info.setPath("$");
        info.setKey("extra");
        info.setValue("v");
        handle.setAddBodyKeys(java.util.List.of(info));

        Class<?> decoratorClass = Class.forName("org.apache.shenyu.plugin.modify.response.ModifyResponsePlugin$ModifyResponseDecorator");
        Constructor<?> ctor = decoratorClass.getDeclaredConstructor(ServerWebExchange.class, ModifyResponseRuleHandle.class);
        ctor.setAccessible(true);
        Object decorator = ctor.newInstance(exchange, handle);

        DataBuffer buffer = new DefaultDataBufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        java.lang.reflect.Method writeWith = decoratorClass.getMethod("writeWith", org.reactivestreams.Publisher.class);
        writeWith.setAccessible(true);
        String outcome;
        try {
            ((Mono<Void>) writeWith.invoke(decorator, Mono.just(buffer))).block();
            outcome = "response written";
        } catch (Throwable t) {
            Throwable cause = t.getCause() == null ? t : t.getCause();
            outcome = "THROWS " + cause.getClass().getName() + ": " + cause.getMessage();
        }
        System.out.printf("contentType=%-10s body=%-18s -> %s%n",
                String.valueOf(contentType), "\"" + body + "\"", outcome);
    }
}

import org.apache.shenyu.sdk.core.ShenyuRequest;
import org.apache.shenyu.sdk.core.common.RequestTemplate;
import org.apache.shenyu.sdk.spring.annotation.RequestHeaderParameterProcessor;
import org.apache.shenyu.sdk.spring.annotation.RequestParamParameterProcessor;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Spring SDK argument processors, called exactly as ShenyuClientMethodHandler#targetProcessor does:
 *   processor.processArgument(request, annotation, args[paramIndex])
 */
public final class P04SdkHeaderValues {

    interface Api {
        void withHeader(@RequestHeader("X-Tenant-Id") Long tenantId);

        void withStringHeader(@RequestHeader("X-Mode") String mode);

        void withListHeader(@RequestHeader("X-Scopes") List<String> scopes);

        void withQuery(@RequestParam("page") Integer page);
    }

    public static void main(String[] args) throws Exception {
        RequestHeaderParameterProcessor headerProcessor = new RequestHeaderParameterProcessor();
        RequestParamParameterProcessor queryProcessor = new RequestParamParameterProcessor();

        System.out.println("processor = " + headerProcessor.getClass().getSimpleName());
        header(headerProcessor, "withHeader", 42L, "Long 42");
        header(headerProcessor, "withStringHeader", "fast", "\"fast\" (control)");
        header(headerProcessor, "withListHeader", List.of("read", "write"), "List[read, write]");

        System.out.println();
        System.out.println("control: the same value types are supported for @RequestParam (buildQuery)");
        query(queryProcessor, "withQuery", 42);
    }

    private static void header(final RequestHeaderParameterProcessor processor, final String methodName,
                               final Object arg, final String label) throws Exception {
        ShenyuRequest request = newRequest(methodName);
        Annotation annotation = annotation(methodName, RequestHeader.class);
        processor.processArgument(request, annotation, arg);
        Map<String, Collection<String>> headers = new TreeMap<>(request.getHeaders());
        headers.remove("Content-Type");
        System.out.printf("@RequestHeader arg=%-20s -> headers=%s%n", label, headers);
    }

    private static void query(final RequestParamParameterProcessor processor, final String methodName,
                              final Object arg) throws Exception {
        ShenyuRequest request = newRequest(methodName);
        Annotation annotation = annotation(methodName, RequestParam.class);
        processor.processArgument(request, annotation, arg);
        System.out.printf("@RequestParam  arg=%-20s -> url=%s%n", "Integer 42", request.getUrl());
    }

    private static ShenyuRequest newRequest(final String methodName) throws Exception {
        Method method = Api.class.getMethod(methodName, paramType(methodName));
        RequestTemplate template = new RequestTemplate();
        template.setName("demo");
        template.setUrl("http://gateway:9195/demo");
        template.setHttpMethod(ShenyuRequest.HttpMethod.GET);
        template.setMethod(method);
        return template.request();
    }

    private static Class<?> paramType(final String methodName) {
        return switch (methodName) {
            case "withHeader" -> Long.class;
            case "withStringHeader" -> String.class;
            case "withListHeader" -> List.class;
            default -> Integer.class;
        };
    }

    private static Annotation annotation(final String methodName, final Class<? extends Annotation> type) throws Exception {
        Method method = Api.class.getMethod(methodName, paramType(methodName));
        for (Annotation candidate : method.getParameterAnnotations()[0]) {
            if (type.isInstance(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("annotation not found: " + type);
    }
}

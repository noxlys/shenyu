import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.shenyu.alert.exception.AlertNoticeException;
import org.apache.shenyu.alert.model.AlertReceiverDTO;
import org.apache.shenyu.alert.strategy.CommonRobotNotifyResp;
import org.apache.shenyu.common.dto.AlarmContent;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;
import org.thymeleaf.TemplateEngine;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * DingTalkRobotAlertNotifyStrategy#send against a webhook that answers 200 with a body that
 * carries no errcode (proxy error page, {"code":...}, empty JSON). The comparison
 * `getErrCode() == 0` unboxes a null Integer; the catch block then drops the cause.
 */
public final class P08AlertNpeAndCause {

    public static void main(String[] args) throws Exception {
        ObjectMapper mapper = new ObjectMapper();

        System.out.println("body parsed from {\"code\":0,\"msg\":\"ok\"} : errCode="
                + mapper.readValue("{\"code\":0,\"msg\":\"ok\"}", CommonRobotNotifyResp.class).getErrCode());

        CommonRobotNotifyResp body = mapper.readValue("{\"code\":0,\"msg\":\"ok\"}", CommonRobotNotifyResp.class);
        System.out.println("evaluating the strategy expression: responseEntity.getBody().getErrCode() == 0");
        try {
            boolean ok = body.getErrCode() == 0;
            System.out.println("  -> " + ok);
        } catch (Throwable t) {
            System.out.println("  -> THROWS " + t.getClass().getName() + ": " + t.getMessage());
        }

        // Now the real strategy, with a RestTemplate that returns exactly that 200 response
        Class<?> strategyClass = Class.forName("org.apache.shenyu.alert.strategy.DingTalkRobotAlertNotifyStrategy");
        java.lang.reflect.Constructor<?> ctor = strategyClass.getDeclaredConstructor();
        ctor.setAccessible(true);
        Object strategy = ctor.newInstance();
        RestTemplate restTemplate = mock(RestTemplate.class);
        when(restTemplate.postForEntity(anyString(), any(), eq(CommonRobotNotifyResp.class)))
                .thenReturn(ResponseEntity.ok(body));
        TemplateEngine templateEngine = mock(TemplateEngine.class);
        when(templateEngine.process(anyString(), any())).thenReturn("alert body");
        inject(strategy, "restTemplate", restTemplate);
        inject(strategy, "templateEngine", templateEngine);

        AlertReceiverDTO receiver = new AlertReceiverDTO();
        receiver.setAccessToken("token");
        AlarmContent alert = new AlarmContent.Builder().title("disk").content("85%").level((byte) 0).build();

        Method send = strategyClass.getDeclaredMethod("send", AlertReceiverDTO.class, AlarmContent.class);
        send.setAccessible(true);
        try {
            send.invoke(strategy, receiver, alert);
            System.out.println("strategy returned normally");
        } catch (java.lang.reflect.InvocationTargetException e) {
            AlertNoticeException wrapper = (AlertNoticeException) e.getCause();
            System.out.println();
            System.out.println("AlertNoticeException message = " + wrapper.getMessage());
            System.out.println("AlertNoticeException cause   = " + wrapper.getCause());
            // AlertDispatchServiceImpl#sendNotify (line 148) does exactly this:
            System.out.println("admin log line               = DispatchTask sendNoticeMsg error, message: " + wrapper.getMessage());
            System.out.println("stack trace available        = " + (wrapper.getStackTrace().length > 0 ? "only wrapper frames" : "none"));
        }
    }

    private static void inject(final Object target, final String field, final Object value) throws Exception {
        Field f = target.getClass().getSuperclass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }
}

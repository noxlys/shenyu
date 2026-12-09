import org.apache.shenyu.admin.service.impl.UpstreamCheckService;
import org.apache.shenyu.register.common.config.ShenyuRegisterCenterConfig;
import org.apache.shenyu.common.dto.convert.selector.CommonUpstream;
import org.apache.shenyu.loadbalancer.cache.UpstreamCheckTask;
import org.apache.shenyu.loadbalancer.entity.Upstream;
import org.apache.shenyu.common.utils.UpstreamCheckUtils;

import java.lang.reflect.Method;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Same malformed upstream URL, two call sites:
 *  - gateway: UpstreamCheckTask#check wrapped in try/catch(RuntimeException) -> probe fails
 *  - admin:   UpstreamCheckService#checkAndSubmit calls it bare -> exception escapes to the caller
 */
public final class P03AdminProbeGuard {

    public static void main(String[] args) throws Exception {
        String[] urls = {"127.0.0.1:notaport", "HTTP://127.0.0.1:8080", "[::1]:8080"};
        System.out.println("--- UpstreamCheckUtils.checkUrl (shenyu-common) ---");
        for (String url : urls) {
            try {
                System.out.printf("checkUrl(%-24s) = %s%n", "\"" + url + "\"", UpstreamCheckUtils.checkUrl(url, 50));
            } catch (Throwable t) {
                System.out.printf("checkUrl(%-24s) THROWS %s: %s%n", "\"" + url + "\"",
                        t.getClass().getName(), t.getMessage());
            }
        }

        System.out.println();
        System.out.println("--- gateway call site: UpstreamCheckTask#check (guarded) ---");
        UpstreamCheckTask task = new UpstreamCheckTask(30);
        Method check = UpstreamCheckTask.class.getDeclaredMethod("check", String.class, Upstream.class, AtomicLong.class);
        check.setAccessible(true);
        Upstream upstream = Upstream.builder().url("127.0.0.1:notaport").weight(100).status(true).healthCheckEnabled(true).build();
        try {
            Object result = check.invoke(task, "selector-1", upstream, new AtomicLong());
            Object healthy = result.getClass().getMethod("getUpstream").invoke(result).getClass()
                    .getMethod("isHealthy").invoke(result.getClass().getMethod("getUpstream").invoke(result));
            System.out.println("result = " + result.getClass().getSimpleName() + ", still healthy = " + healthy);
        } catch (Throwable t) {
            System.out.println("THROWS " + t.getClass().getName() + " " + t.getCause());
        }

        System.out.println();
        System.out.println("--- admin call site: UpstreamCheckService#checkAndSubmit (no guard) ---");
        Properties props = new Properties();
        props.setProperty("checked", "true");
        ShenyuRegisterCenterConfig config = new ShenyuRegisterCenterConfig();
        config.setRegisterType("http");
        config.setProps(props);
        UpstreamCheckService service = new UpstreamCheckService(null, null, null, null, config, null, null);
        CommonUpstream common = new CommonUpstream();
        common.setUpstreamUrl("127.0.0.1:notaport");
        common.setUpstreamHost("127.0.0.1");
        common.setProtocol("http://");
        common.setHealthCheckEnabled(true);
        try {
            service.checkAndSubmit("selector-1", common);
            System.out.println("checkAndSubmit returned normally");
        } catch (Throwable t) {
            System.out.println("checkAndSubmit THROWS " + t.getClass().getName() + ": " + t.getMessage()
                    + "  <-- escapes into the registration request");
        }
    }
}

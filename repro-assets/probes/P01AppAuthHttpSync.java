import com.google.gson.JsonObject;
import org.apache.shenyu.common.dto.AppAuthData;
import org.apache.shenyu.common.dto.ConfigData;
import org.apache.shenyu.common.enums.ConfigGroupEnum;
import org.apache.shenyu.common.utils.GsonUtils;
import org.apache.shenyu.plugin.sign.cache.SignAuthDataCache;
import org.apache.shenyu.plugin.sign.subscriber.SignAuthDataSubscriber;
import org.apache.shenyu.sync.data.api.AuthDataSubscriber;
import org.apache.shenyu.sync.data.http.refresh.AppAuthDataRefresh;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Reproduces the HTTP long-polling snapshot applied by AppAuthDataRefresh:
 * the wire payload is exactly what HttpSyncDataService hands to DataRefreshFactory#executor.
 */
public final class P01AppAuthHttpSync {

    public static void main(String[] args) {
        SignAuthDataCache cache = SignAuthDataCache.getInstance();
        cache.cleanAuthData();

        AtomicInteger subscribeCalls = new AtomicInteger();
        AtomicInteger unsubscribeCalls = new AtomicInteger();
        List<AuthDataSubscriber> subscribers = new ArrayList<>();
        subscribers.add(new SignAuthDataSubscriber());
        subscribers.add(new AuthDataSubscriber() {
            public void onSubscribe(final AppAuthData data) { subscribeCalls.incrementAndGet(); }
            public void unSubscribe(final AppAuthData data) { unsubscribeCalls.incrementAndGet(); }
        });

        AppAuthData kept = AppAuthData.builder().appKey("kept-key").appSecret("kept-secret").enabled(true).build();
        AppAuthData revoked = AppAuthData.builder().appKey("revoked-key").appSecret("revoked-secret").enabled(true).build();

        AppAuthDataRefresh refresh = new AppAuthDataRefresh(subscribers);

        refresh.refresh(payload(1000L, "m1", List.of(kept, revoked)));
        boolean before = cache.obtainAuthData("revoked-key") != null;

        // dashboard deletes revoked-key -> admin rebuilds the APP_AUTH group and notifies the poller
        refresh.refresh(payload(2000L, "m2", List.of(kept)));
        boolean after = cache.obtainAuthData("revoked-key") != null;

        System.out.println("snapshot#1 (t=1000) rows   : [kept-key, revoked-key]");
        System.out.println("snapshot#2 (t=2000) rows   : [kept-key]          <- revoked-key deleted in admin");
        System.out.println("containsKey(revoked) @t1   : " + before);
        System.out.println("containsKey(revoked) @t2   : " + after + "              <- expected false");
        System.out.println("onSubscribe  callbacks     : " + subscribeCalls.get());
        System.out.println("unSubscribe  callbacks     : " + unsubscribeCalls.get() + "              <- expected 1");
        System.out.println("sign cache size            : " + cacheEntries());
        System.out.println("secret still usable        : " + (cache.obtainAuthData("revoked-key") == null
                ? "no" : cache.obtainAuthData("revoked-key").getAppSecret()));
        System.out.println("VERDICT                    : " + (after ? "REVOKED CREDENTIAL REMAINS ACTIVE" : "removed"));
    }

    private static JsonObject payload(final long lastModifyTime, final String md5, final List<AppAuthData> rows) {
        ConfigData<AppAuthData> config = new ConfigData<>();
        config.setLastModifyTime(lastModifyTime);
        config.setMd5(md5);
        config.setData(rows);
        JsonObject root = new JsonObject();
        root.add(ConfigGroupEnum.APP_AUTH.name(), GsonUtils.getGson().toJsonTree(config));
        return root;
    }

    @SuppressWarnings("unchecked")
    private static int cacheEntries() {
        try {
            java.lang.reflect.Field field = SignAuthDataCache.class.getDeclaredField("AUTH_MAP");
            field.setAccessible(true);
            return ((java.util.Map<String, AppAuthData>) field.get(SignAuthDataCache.getInstance())).size();
        } catch (Exception e) {
            return -1;
        }
    }
}

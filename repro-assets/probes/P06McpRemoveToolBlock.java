import io.modelcontextprotocol.server.McpAsyncServer;
import org.apache.shenyu.plugin.mcp.server.manager.ShenyuMcpServerManager;
import reactor.core.publisher.Mono;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * McpServerPluginDataHandler calls ShenyuMcpServerManager#removeTool on the data-sync thread.
 * addTool bounds its block with timeout(10s); removeTool is an unbounded block().
 */
public final class P06McpRemoveToolBlock {

    public static void main(String[] args) throws Exception {
        ShenyuMcpServerManager manager = new ShenyuMcpServerManager();

        McpAsyncServer server = mock(McpAsyncServer.class);
        // the MCP session is gone / the transport never answers: the publisher never completes
        when(server.removeTool("tool-a")).thenReturn(Mono.never());
        when(server.addTool(org.mockito.ArgumentMatchers.any())).thenReturn(Mono.never());

        Map<String, McpAsyncServer> sharedServerMap = mapOf(manager);
        String key = processPath(manager, "/mcp");
        sharedServerMap.put(key, server);
        System.out.println("sharedServerMap key        = " + key + " -> mocked McpAsyncServer whose publisher never completes");

        CountDownLatch started = new CountDownLatch(1);
        Thread syncThread = new Thread(() -> {
            started.countDown();
            manager.removeTool("/mcp", "tool-a");
            System.out.println("removeTool returned");
        }, "shenyu-data-sync-callback");
        syncThread.setDaemon(true);
        syncThread.start();
        started.await();

        long start = System.nanoTime();
        Thread.sleep(8000);
        long waitedMs = (System.nanoTime() - start) / 1_000_000L;
        System.out.println("after " + waitedMs + " ms: removeTool returned? " + !syncThread.isAlive());
        System.out.println("sync thread state          = " + syncThread.getState());
        StackTraceElement[] stack = syncThread.getStackTrace();
        System.out.println("blocked at                 = " + firstReactorFrame(stack));

        // control: addTool has an explicit timeout, so the same never-completing publisher is bounded
        long addStart = System.nanoTime();
        manager.addTool("/mcp", "tool-b", "desc", "{}", "{}");
        long addMs = (System.nanoTime() - addStart) / 1_000_000L;
        System.out.println("control addTool bounded    = returned after " + addMs + " ms (timeout 10s), thread alive="
                + syncThread.isAlive());

        syncThread.interrupt();
        syncThread.join(2000);
        System.out.println("after interrupt            = thread alive=" + syncThread.isAlive()
                + ", state=" + syncThread.getState());
        System.out.println("VERDICT                    = removeTool has no timeout; the data-sync thread stays parked");
    }

    private static String firstReactorFrame(final StackTraceElement[] stack) {
        for (StackTraceElement frame : stack) {
            if (frame.getClassName().startsWith("reactor.") || frame.getClassName().startsWith("java.util.concurrent")) {
                return frame.getClassName() + "." + frame.getMethodName() + ":" + frame.getLineNumber();
            }
        }
        return stack.length == 0 ? "<none>" : stack[0].toString();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, McpAsyncServer> mapOf(final ShenyuMcpServerManager manager) throws Exception {
        Field field = ShenyuMcpServerManager.class.getDeclaredField("sharedServerMap");
        field.setAccessible(true);
        return (Map<String, McpAsyncServer>) field.get(manager);
    }

    private static String processPath(final ShenyuMcpServerManager manager, final String path) throws Exception {
        Method method = ShenyuMcpServerManager.class.getDeclaredMethod("processPath", String.class);
        method.setAccessible(true);
        return (String) method.invoke(manager, path);
    }
}

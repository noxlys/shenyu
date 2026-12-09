import com.google.gson.JsonObject;
import org.apache.shenyu.common.enums.SwaggerVersion;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Reproduces OpenAPI/Swagger import recursion in SwaggerDocParser#buildDocParameters. */
public final class P02SwaggerCyclicRef {

    public static void main(String[] args) throws Exception {
        Class<?> parserClass = Class.forName("org.apache.shenyu.admin.service.manager.impl.SwaggerDocParser");
        Object parser = parserClass.getDeclaredConstructor().newInstance();
        Method build = parserClass.getDeclaredMethod("buildDocParameters", String.class, JsonObject.class, boolean.class, SwaggerVersion.class);
        build.setAccessible(true);

        run(build, parser, "control: self reference A -> A", SwaggerVersion.V3, selfRef());
        run(build, parser, "control: plain tree A -> B (no cycle)", SwaggerVersion.V3, tree());
        run(build, parser, "defect:  mutual cycle A -> B -> A (OpenAPI 3)", SwaggerVersion.V3, cycle("components", "schemas"));
        run(build, parser, "defect:  mutual cycle A -> B -> A (Swagger 2)", SwaggerVersion.V2, cycle("definitions", null));
    }

    private static void run(final Method build, final Object parser, final String label,
                            final SwaggerVersion version, final JsonObject doc) {
        long start = System.nanoTime();
        try {
            Object out = build.invoke(parser, "A", doc, true, version);
            long ms = (System.nanoTime() - start) / 1_000_000L;
            System.out.printf("%-46s -> OK   (%d ms)%n", label, ms);
        } catch (InvocationTargetException e) {
            long ms = (System.nanoTime() - start) / 1_000_000L;
            Throwable cause = e.getCause();
            int frames = cause.getStackTrace().length;
            System.out.printf("%-46s -> %s (%d ms, %d frames in trace, %s)%n",
                    label, cause.getClass().getName(), ms, frames,
                    cause.getClass() == StackOverflowError.class ? "fatal Error, not caught by catch(Exception)" : "unexpected");
        } catch (Exception e) {
            System.out.printf("%-46s -> %s%n", label, e);
        }
    }

    private static JsonObject selfRef() {
        JsonObject a = new JsonObject();
        JsonObject props = new JsonObject();
        props.add("self", ref("#/components/schemas/A"));
        a.add("properties", props);
        return doc("components", "schemas", "A", a);
    }

    private static JsonObject tree() {
        JsonObject b = new JsonObject();
        b.add("properties", new JsonObject());
        JsonObject a = new JsonObject();
        JsonObject props = new JsonObject();
        props.add("b", ref("#/components/schemas/B"));
        a.add("properties", props);
        JsonObject doc = doc("components", "schemas", "A", a);
        doc.getAsJsonObject("components").getAsJsonObject("schemas").add("B", b);
        return doc;
    }

    private static JsonObject cycle(final String root, final String nested) {
        JsonObject a = new JsonObject();
        JsonObject aProps = new JsonObject();
        aProps.add("b", ref("#/components/schemas/B"));
        a.add("properties", aProps);

        JsonObject b = new JsonObject();
        JsonObject bProps = new JsonObject();
        bProps.add("a", ref("#/components/schemas/A"));
        b.add("properties", bProps);

        if (nested == null) {
            aProps.add("b", ref("#/definitions/B"));
            bProps.add("a", ref("#/definitions/A"));
            JsonObject doc = new JsonObject();
            JsonObject defs = new JsonObject();
            defs.add("A", a);
            defs.add("B", b);
            doc.add("definitions", defs);
            return doc;
        }
        return doc(root, nested, "A", a, "B", b);
    }

    private static JsonObject doc(final String root, final String nested, final String name, final JsonObject schema) {
        JsonObject doc = new JsonObject();
        JsonObject container = new JsonObject();
        JsonObject schemas = new JsonObject();
        schemas.add(name, schema);
        container.add(nested, schemas);
        doc.add(root, container);
        return doc;
    }

    private static JsonObject doc(final String root, final String nested, final String n1, final JsonObject s1,
                                  final String n2, final JsonObject s2) {
        JsonObject doc = doc(root, nested, n1, s1);
        doc.getAsJsonObject(root).getAsJsonObject(nested).add(n2, s2);
        return doc;
    }

    private static JsonObject ref(final String target) {
        JsonObject ref = new JsonObject();
        ref.addProperty("$ref", target);
        return ref;
    }
}

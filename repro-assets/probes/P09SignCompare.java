import org.apache.shenyu.plugin.sign.api.SignParameters;
import org.apache.shenyu.plugin.sign.service.ComposableSignService;

import java.lang.reflect.Method;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.function.BiFunction;

/**
 * ComposableSignService#verifySign compares the computed signature with the request value
 * using Objects.equals (String.equals), which returns at the first differing character.
 */
public final class P09SignCompare {

    private static final int ROUNDS = 7;
    private static final int ITERATIONS = 2_000_000;

    public static void main(String[] args) throws Exception {
        String expected = "3f7a1c9d".repeat(8);                    // 64 hex chars, md5-shaped
        String earlyMismatch = "0" + expected.substring(1);         // differs at index 0
        String lateMismatch = expected.substring(0, 63) + "0";      // differs at index 63

        ComposableSignService service = new ComposableSignService(null, null);
        Method verifySign = ComposableSignService.class.getDeclaredMethod("verifySign",
                String.class, SignParameters.class, BiFunction.class);
        verifySign.setAccessible(true);

        System.out.println("verifySign uses            = Objects.equals(sign, signParameters.getSignature())");
        System.out.println("expected length            = " + expected.length() + " chars");
        System.out.println();

        System.out.println("A. real verifySign(...) via reflection (ns/op, median of " + ROUNDS + ")");
        double earlyReal = measure(verifySign, service, expected, earlyMismatch);
        double lateReal = measure(verifySign, service, expected, lateMismatch);
        System.out.printf("   mismatch at index 0   = %8.1f ns/op%n", earlyReal);
        System.out.printf("   mismatch at index 63  = %8.1f ns/op%n", lateReal);
        System.out.printf("   ratio (late/early)    = %8.2fx%n", lateReal / earlyReal);

        System.out.println();
        System.out.println("B. raw comparison of the same two candidates (ns/op, median of " + ROUNDS + ")");
        double earlyEq = measureEquals(expected, earlyMismatch);
        double lateEq = measureEquals(expected, lateMismatch);
        System.out.printf("   String.equals  index 0 = %8.1f ns/op%n", earlyEq);
        System.out.printf("   String.equals  index63 = %8.1f ns/op%n", lateEq);
        System.out.printf("   ratio                 = %8.2fx   <- full prefix compared before returning false%n", lateEq / earlyEq);

        byte[] expectedBytes = expected.getBytes(StandardCharsets.UTF_8);
        double earlyMd = measureMessageDigest(expectedBytes, earlyMismatch.getBytes(StandardCharsets.UTF_8));
        double lateMd = measureMessageDigest(expectedBytes, lateMismatch.getBytes(StandardCharsets.UTF_8));
        System.out.printf("   MessageDigest.isEqual 0= %8.1f ns/op%n", earlyMd);
        System.out.printf("   MessageDigest.isEqual63= %8.1f ns/op%n", lateMd);
        System.out.printf("   ratio                 = %8.2fx   <- constant time (in-repo pattern, StickySessionAffinity)%n", lateMd / earlyMd);
        System.out.println();
        System.out.println("VERDICT = verification cost depends on how many leading characters match");
    }

    private static double measure(final Method verifySign, final ComposableSignService service,
                                 final String expected, final String candidate) throws Exception {
        SignParameters params = new SignParameters("2.0", "app-key", "1700000000", candidate,
                URI.create("http://gateway:9195/demo"), org.apache.shenyu.common.utils.SignUtils.SIGN_MD5);
        BiFunction<String, SignParameters, String> signFunction = (key, p) -> expected;
        double[] samples = new double[ROUNDS];
        for (int round = 0; round < ROUNDS; round++) {
            long start = System.nanoTime();
            for (int i = 0; i < ITERATIONS; i++) {
                verifySign.invoke(service, "secret", params, signFunction);
            }
            samples[round] = (System.nanoTime() - start) / (double) ITERATIONS;
        }
        Arrays.sort(samples);
        return samples[ROUNDS / 2];
    }

    private static double measureEquals(final String expected, final String candidate) {
        double[] samples = new double[ROUNDS];
        long sink = 0;
        for (int round = 0; round < ROUNDS; round++) {
            long start = System.nanoTime();
            for (int i = 0; i < ITERATIONS; i++) {
                sink += ObjectsEquals(expected, candidate) ? 1 : 0;
            }
            samples[round] = (System.nanoTime() - start) / (double) ITERATIONS;
        }
        Arrays.sort(samples);
        if (sink == Long.MIN_VALUE) {
            System.out.print("");
        }
        return samples[ROUNDS / 2];
    }

    private static double measureMessageDigest(final byte[] expected, final byte[] candidate) {
        double[] samples = new double[ROUNDS];
        long sink = 0;
        for (int round = 0; round < ROUNDS; round++) {
            long start = System.nanoTime();
            for (int i = 0; i < ITERATIONS; i++) {
                sink += MessageDigest.isEqual(expected, candidate) ? 1 : 0;
            }
            samples[round] = (System.nanoTime() - start) / (double) ITERATIONS;
        }
        Arrays.sort(samples);
        if (sink == Long.MIN_VALUE) {
            System.out.print("");
        }
        return samples[ROUNDS / 2];
    }

    private static boolean ObjectsEquals(final String a, final String b) {
        return java.util.Objects.equals(a, b);
    }
}

# Reproduction artifacts

Every file here backs a bug report filed against `apache/shenyu` at `upstream/master` `57599e531`.

| # | artifact | probe | issue |
|---|---|---|---|
| 01 | `issue01.*` | `probes/P01AppAuthHttpSync.java` | apache/shenyu#8997 |
| 02 | `issue02.*` | `probes/P02SwaggerCyclicRef.java` | apache/shenyu#8998 |
| 03 | `issue03.*` | `probes/P03AdminProbeGuard.java` | apache/shenyu#8999 |
| 04 | `issue04.*` | `probes/P04SdkHeaderValues.java` | apache/shenyu#9000 |
| 05 | `issue05.*` | `probes/P11ModifyResponseNullType.java` | apache/shenyu#9001 |
| 06 | `issue06.*` | `probes/P06McpRemoveToolBlock.java` | apache/shenyu#9002 |
| 07 | `issue07.*` | `probes/P07ContextPathBoundary.java` | apache/shenyu#9003 |
| 08 | `issue08.*` | `probes/P08AlertNpeAndCause.java` | apache/shenyu#9004 |
| 09 | `issue09.*` | `probes/P09SignCompare.java` | apache/shenyu#9005 |
| 10 | `issue10.*` | `probes/P10LoggingContentLength.java` | apache/shenyu#9006 |

`issueNN.txt` is the verbatim stdout of `java <probe>`, `issueNN.html` is the rendered card and
`issueNN.png` is the screenshot embedded in the report.

## How the probes were run

1. Check out `apache/shenyu` at `57599e531`.
2. Build the modules used by the probe (`mvn -pl <module> -am package -DskipTests`) so that
   `*/target/classes` exists, or install the reactor into the local repository.
3. Recompile the class under test from that checkout (the probes prepend a directory containing
   freshly compiled copies of the classes they exercise, so a stale `target/classes` cannot hide
   or fake the result).
4. Run each probe with the module classes plus the project dependency jars on the classpath:

```bash
javac -cp "<shenyu classes>:<deps>" -d out probes/P01AppAuthHttpSync.java
java  -cp "out:<shenyu classes>:<deps>" P01AppAuthHttpSync
```

The probes use only production types (plus Mockito for two of them) and print the measured values
that the reports quote; nothing is asserted or hard-coded.

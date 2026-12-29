# Stage 1B.3A audit evidence

The diagnostic app was an isolated clone of `8f7da982101e3c71862f8cb9592231700c4cf828`. Its version catalog substituted Gson 2.15.0 for the direct Kotlin Serialization JSON dependency. A temporary Kotlin function called the streaming reader on a fixed local string supplying the existing greeting. This made the parser reachable in both the debug and release builds without involving a network request. Temporary JUnit tests compiled the same Java corpus into test and androidTest. Kotlin called the Java corpus in each.

The standalone corpus requires the verified Gson JAR and JDK. Run it from the workspace with the verified Maven Central artifact as the classpath:

```powershell
& "$env:JAVA_HOME/bin/java.exe" --class-path $GsonJar docs/audits/stage-1b3a/StrictGsonCorpus.java
```

For the baseline probe, use the JSON and Core JVM 1.13.0 JARs and Kotlin stdlib 2.4.21 on the classpath. Launch [KotlinTreeBaseline.java](KotlinTreeBaseline.java) in the same way. The scripts use generated or literal synthetic input. The output contains checks and sanitized outcomes. [Gson corpus result](jvm-corpus.txt) · [Kotlin tree baseline result](kotlin-tree-baseline.txt)

For the startup observation, use the workflow established in Stage 1B.2A.5. Boot the installed API 37 image in a fresh read-only session, disable snapshots, record active Wi-Fi traffic with Netsim `--pcap`, and compare app UID and tagged stats before and after the 30-second window. Capture app markers and Binder activity using Perfetto. The idle control follows the same procedure with the application unopened. Keep raw captures and APKs out of Git. [Prior privacy method](../stage-1b2a5/method.md)

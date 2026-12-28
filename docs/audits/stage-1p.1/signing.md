# Signing evidence · SC-07

**Production APK verification passed. Signing approval blocked.** [Inherited requirement](../../stages/STAGE-1O.2C.5B.md#mandatory-stage-1p1-check) · [Input and output digests](hashes.tsv) · [Owner steps](owner.md)

**1P.1B.** The owner retained both objects below. See [accepted dispositions and exceptions](assessment.md). The original hold applies before future production use.

## Production review

**Owner statement.** The owner created the identity in Studio (alias tunescape-release), generated the signed release, read the certificate with keytool, verified with Build Tools 36.0.0 (Verifies), compared fingerprints, recorded the APK checksum and secured the key, password and checksum. The owner deliberately skipped the additional disposable rehearsal in this Studio installation. This bypassed the documented pre-use hold point. Custody, alias, recovery, original JVMs and signing session were not independently observed. No production store access or production session logs were used.

**Independent checks.** Existing APK, 4898787 bytes. Both SHA-256 values match the owner's record.

| Object | SHA-256 |
| --- | --- |
| Public signer certificate | 8C10E25A8B7B4EF5239962AC93DE536DB16734E01840F8A1A9B22EEABB4F2912 |
| Signed APK | 32D301B435087B7EF4016E3B9193EE074EE541A5BD2C795522E339B738DC8088 |

Build Tools 36.0.0 apksigner.jar matched SDK-tool in hashes.tsv. Batch verify --Werr --verbose --print-certs returned 0. Explicit API 24–37 verification also returned 0. One RSA-2048 signer, v2 verified, v1/v3/v3.1/v4 and stamp reported false. The verifier did not verify a separate v4 sidecar. SDK apksig read a self-issued SHA256withRSA certificate valid 2026-12-28 through 2076-12-15 UTC. The certificate pin is the owner's keytool result. V2 covers the full declared range from Android 7.0. No legacy v1 requirement. No demonstrated rotation lineage or incremental install support. These are host checks.

AAPT2 badging and binary manifest plus release output metadata confirm io.github.grzesiekkedzior.tunescape, 1.0.0 (1), min 24, target and compile 37. Neither debuggable nor testOnly is set. Internet, network state, foreground service, media playback and the app signature permission match the earlier manifest. Exported launcher and playback service, private startup provider, privileged Bluetooth activity and DUMP-protected receiver agree. zipalign -c -P 16 4 passed. See [entry coverage and revision delta](README.md#production-comparison--sc-06).

Two separate disposable copies outside Git, SDK verify --verbose --print-certs. XOR 1 at zero-based offset 1024 failed v2 CHUNKED_SHA256 integrity (exit 1). Removing the last 32 bytes failed ZIP parsing, missing end record (exit 1). Only the first tests signed content integrity. Copies removed, original hash unchanged. Neither case establishes advisory exclusion.

**Verification environment.** Temurin 25.0.5.1. Filtered JCA trace on SDK CLI verification selected SunRsaSign 25 for SHA256withRSA. SDK ApkVerifier API replay loaded SUN X509Factory and selected SunRsaSign, with no BC class observed. The Java warning concerns Conscrypt native library loading in the verifier JVM. The owner reported a Conscrypt native-loader warning. The local launcher identified org.conscrypt.NativeLibraryUtil. Native access succeeded with a warning even with verifier warnings fatal. This is a future host compatibility issue. Revalidate on JVM or SDK changes. No suppression or environment change.

**Studio path.** Static javap review of installed AI-262.10968.63.2622.17032966, plugins/android/lib/android.jar and sdk-common.jar. NewKeyForm calls KeystoreHelper.createNewStore. Default KeyStore and KeyPairGenerator lookup use JCA selection. generateKeyAndCertificate uses BC X500Name, SubjectPublicKeyInfo, X509v1CertificateBuilder and explicitly constructs BouncyCastleProvider for JcaContentSignerBuilder and JcaX509CertificateConverter. The IDE library intellij.libraries.bouncy.castle.provider.jar contains these builder classes and reports provider 1.84 in bytecode. The PGP bundle reports 1.84. Distinguish the locked Gradle BC 1.80.2 artifacts. GradleSignStep and ExportSignedPackageWizard.doBuildAndSignGradleProject delegate to GradleBuildInvoker. The release metadata and v2 result fit the AGP/apksig 9.5.3 rehearsal below. Installed code shows the available route, without establishing production class origins, exact runtime selection or worker behavior. The verifier cannot identify the signing provider.

**5B / SC-01–02 · Historical assessment before owner decisions.** The original uncertainties follow.

1. Composite verification excluded for this single ordinary RSA verification. IDE certificate construction involves BC operator code. Establish any other verification consumers before excluding the whole workflow.
2. Name constraints excluded for direct leaf pinning. Confirm no imported chains or PKIX checks in Studio or workers.
3. RSA verification excluded from the BC path in the traced independent check. Production verification and private operations remain untraced. IDE certificate signing alone does not establish RSA verification.
4. ASN.1 processing is directly relevant to the installed IDE builder. Controlled local data limits exposure. Lazy parsing and actual library selection remain unresolved. Require explicit review of this path.

For future operations require sanitized version and provider evidence for IDE generation, store access, certificate processing, Gradle workers, APK signing and verification. Resolve each relevant finding and inherited tool trust decision before use.

**SC-07 · partial.** Pin and file digest confirmed. Require owner confirmation of signer history and package rights, protected recovery, isolated signing environment, exact mapping retention, approved channel identity and authenticated checksum and source provenance delivery before release. Custody confirmation alone does not demonstrate recovery.

## Two local exercises

Only generated, short-lived, self-signed RSA-2048 identities were used. Separate temporary JKS stores outside the repository, random process-only passwords, no personal subject, no supplied chain, no service. The temporary stores were removed in finally blocks. Test fingerprints below are excluded from the production trust record.

1. SDK control. Temurin keytool 25.0.5.1 generated the 30-day key. Used Java with the SDK Build Tools 36.0.0 `lib/apksigner.jar` (CLI 0.9, SHA-256 `3716D9311E55D2B0918A2FD9D54BA9E406C5F6ABEEA700B287F11259BC163DEC`), default schemes, separate output, ephemeral environment input and unsigned A. The launcher reported a native-access warning. Verification with `verify --verbose --print-certs` returned 0 and matched the independent keytool certificate SHA-256 `91d8f43ceac27f65ec16a6460229b53280acf8dccf96bdc64b6a31d6941a336f`. One signer, v2 and v3 true. v1, v3.1, v4 and source stamp false in APK verification. A separate disposable idsig was generated. The ZIP retained the 209 original entries plus three JAR metadata files. Scheme reporting at min 24 is the criterion.
2. Gradle release packaging. In the isolated 3C replay with matching credits, supplied a second 30-day test identity through AGP's injected signing properties in process environment only. Used `:app:assembleRelease --offline --no-build-cache --no-configuration-cache --no-daemon` with a single-use VM. The build completed in 68 s. AGP 9.5.3 with apksig 9.5.3 generated a single v2 signer. SDK verification returned 0, including a separate JBR 25.0.4.1 check. Both matched keytool SHA-256 `d8d8ea380b47b695436041bd4c34c823ff330b30fc0b7dbae10c1da9b4e36bb3`. All 209 entry digests were present in A except the earlier Git revision. v2 covers API 24 onward. This exercised the packaging boundary used by Studio. Studio's wizard, IDE certificate generator and actual owner environment still require observation.

| Input to the same SDK verifier | Exit | Observed result |
| --- | --- | --- |
| Unsigned A | 1 | Missing META-INF/MANIFEST.MF |
| SDK signed copy, single byte changed at offset 1024 | 1 | v3 integrity check, CHUNKED_SHA256 mismatch |
| SDK signed copy, last 32 bytes removed | 1 | ApkFormatException, malformed ZIP |
| AGP signed copy, single byte changed at offset 1024 | 1 | v2 integrity check, CHUNKED_SHA256 mismatch |

Retested the SDK positive case through the batch launcher. Executed the PowerShell verification block in the owner guide with the test file and preset public inputs. The first draft used an array filter incorrectly. After correction the expected fingerprint passed and the ASCII checksum matched Get-FileHash. A substituted 64-zero fingerprint stopped the block. The JDK 25 native-access warning came from Conscrypt loading native code. APK verification with warnings treated as errors succeeded. Test copies were never installed. These controls demonstrate ordinary integrity rejection. They cannot rule out advisory-specific defects.

## Provider evidence

* Used `-Djava.security.debug=provider` for JCA selection and `-Xlog:class+load=info` for class origin. Retained only selected names and outcomes. Class loading alone establishes presence. Tool versions and inputs scope these observations. The JDK providers below report the runtime feature level 25.
* Temurin keytool selected SunRsaSign for RSA generation and SHA384withRSA certificate signing. The SDK signing run loaded JavaKeyStore JKS, KeyProtector and X509Factory (SUN), also loading the PKCS12 implementation during format handling. SHA-256 came from SUN and SHA256withRSA signing and verification from SunRsaSign. The SDK verifier loaded X509Factory and used SunRsaSign for SHA256withRSA verification on the intact and changed samples. JBR also reported SunRsaSign verification. Conscrypt OpenSSLProvider loaded from the SDK JAR. No BC class appeared in the SDK sign or verification traces. JCA fingerprint displays include legacy digests. The trust comparison uses SHA-256.
* The isolated Gradle daemon trace showed GradleKeystoreHelper, KeystoreHelper, SUN JavaKeyStore JKS and KeyProtector at 66.31 s, apksig V2SchemeSigner at 66.82 s, JcaSignerEngine then SunRsaSign RSACore private-operation classes at 66.85 s. X509Factory and SHA256withRSA classes were already loaded. Cached JcaSignerEngine uses JCA Signature.getInstance and initSign. V2SchemeVerifier uses CertificateFactory X.509 and initVerify. This supports a JDK path. The filtered daemon output did not confirm every JCA selection explicitly.
* The same daemon loaded five BC classes. bcpg 1.86 supplied the OpenPGP fingerprint interface. bcpkix and bcprov 1.80.2 supplied OperatorException, OperatorCreationException, ConfigurableProvider and BouncyCastleProvider. No BC ASN.1 decoder, certificate path validator, composite verifier or RSA engine appeared in this daemon trace. Lint and other workers have separate class loaders and processes. The [build lock](../../../buildscript-gradle.lockfile) and [5B assessment](../stage-1o.2c.5b/README.md) remain applicable. The four findings concern tool inputs. No BC dependency was added to the release runtime.
* One locally generated leaf per store. The verifier parses the APK signing block and DER X.509 certificate and checks the public-key signature and content digest. Owner pinning supplies identity. This workflow requires no external CA, PKIX path construction, composite certificate, external certificate import, lineage file, stamp, AAB, remote signing or uploaded private key. Debug keystore handling is outside the release path.

## Four inherited findings

[Original coordinates](../stage-1o.2b/advisories.tsv). These rows describe rehearsal evidence. See [production decisions](assessment.md).

| Finding | Evidence and remaining condition |
| --- | --- |
| [GHSA-wg6q-6289-32hp](https://github.com/advisories/GHSA-wg6q-6289-32hp) · bcpkix | A single conventional RSA key and certificate avoid composite verification. Only operator exceptions observed from this JAR. Reassess composite keys, chain processing or different IDE code. |
| [GHSA-9pwp-9qqc-pr26](https://github.com/advisories/GHSA-9pwp-9qqc-pr26) · bcprov | Name constraints concern certificate path validation. Neither the local self-signed identity nor pinned signer comparison delegates trust to an external issuing chain. Reopen for imported chains or PKIX validation. |
| [GHSA-cggx-vw4r-j93f](https://github.com/advisories/GHSA-cggx-vw4r-j93f) · bcprov | RSA verification is relevant. The SDK trace selected SunRsaSign. AGP used a JCA engine and loaded Sun RSA code. Require explicit provider evidence for the actual signing and verification sessions. A digest mismatch alone cannot exclude this finding. |
| [GHSA-qp49-qgx5-5m26](https://github.com/advisories/GHSA-qp49-qgx5-5m26) · bcprov | Certificate decoding occurs even with a single signer. JDK X.509 classes observed. No BC lazy sequence handling seen. Limit inputs to controlled stores and local builds. Stop for unexpected ASN.1 consumers or data from outside the approved build. |

**Hold point.** For the missed pre-use review, capture exact wizard, JVM, SDK, AGP and provider evidence with a disposable identity on the chosen host. Review generation, keystore recovery, certificate parsing, signing and verification independently. Use a local JVM class-loading trace and filtered provider selection or debugger inspection of provider names in the rehearsal. Include child workers and IDE processes. Avoid arguments, secret values, object dumps and unfiltered logs. Record any IDE-bundled BC version separately. If a provider remains unknown, suspend approval. For each applicable finding require a documented owner decision and review an approved upstream fix before changing tools. Repeat on input drift. Confirm actual production signer continuity and verification results before closing the gate.

## Repository boundary

Tracked-path scan found no keystore, private signing file or signing properties. No signing secret binding found in project Gradle scripts. `git check-ignore` confirmed nested JKS, keystore, key.properties, keystore.properties and environment exclusions. The additional ignore patterns cover common PKCS containers, key files, sidecars and local signing properties. These are safeguards against ordinary staging. Arbitrary names, tracked files, force adds, shell history, crash reports, caches and external systems remain outside this check. Repeat a name-only staged review before each commit. Keep keys, password records, mappings and trace logs outside the project. Only public test fingerprints and sanitized results belong here.

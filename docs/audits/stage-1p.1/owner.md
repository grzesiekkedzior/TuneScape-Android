# Owner guide · sign the direct APK locally

**Current stop point:** Keep the [retained pair](signing.md#production-review) private pending [final handoff](../../stages/STAGE-1P.1.md#1p1--owner-handoff). The approved exceptions cover only the completed operation. Sections 1–3 document the original sequence. Preserve the existing key. Use a separate disposable identity for future provider rehearsals. [Android signing guide](https://developer.android.com/studio/publish/app-signing)

## 1. Prepare the machine

1. Use a private, updated workstation with encrypted storage and an owner-only account. Review the clean commit, Wrapper, plugin inputs, SDK, Studio plugins, Gradle home, init scripts and verification pins. Use an isolated Gradle home and trusted offline inputs. Disable build scans, remote caching and configuration cache for signing. Avoid screen sharing, terminal transcription and verbose production logs.
2. Build the unsigned release first. Check out the approved revision and run `.\gradlew.bat --offline --no-build-cache :app:clean :app:assembleRelease`. Preserve the APK, hash, mapping and actual input inventory privately. Stop on any unexpected change. The signing build executes project and plugin code with access to the key.
3. In Studio check **Help → About**, **Settings → Build Tools → Gradle** and **SDK Manager**. Record the IDE build, runtime, Gradle JVM, Wrapper, AGP and Build Tools. Confirm `io.github.grzesiekkedzior.tunescape` and code 1. Check whether an existing release or registered package already requires a specific certificate. Never replace that identity just to complete the wizard.
4. Rehearse the full process below with a new disposable store in a separate private folder. Observe the actual providers using the [gate instructions](signing.md#provider-evidence). Resolve and document all four findings with the owner. Delete the rehearsal key and test files and close the rehearsal session. Recheck the selected paths before proceeding.

## 2. Create the production identity once · owner only

1. After clearance, open **Build → Generate Signed Bundle / APK** (some versions say **Generate Signed App Bundle or APK**). Choose **APK**, then **app**, then **Create new** beside the keystore field.
2. Select a dedicated encrypted directory outside all repositories, build trees, synchronized folders and download staging. Choose a new keystore file, for example `tunescape-release.jks`. Record the actual format reported by keytool. A suffix alone does not establish format.
3. Generate a long unique random password in an owner-controlled password manager. Enter and confirm it manually. Use a stable alias such as `tunescape-release`. Follow the [Studio password guidance](https://developer.android.com/studio/publish/app-signing) for matching store and key passwords. Leave password saving off. Avoid placing secrets in project settings, properties, commands, chats, screenshots or backups of logs.
4. Choose a single conventional RSA key, 2048 bits or stronger, and SHA-256 or stronger for the self-signature. Use 40 years of validity, at least 25 and longer than the expected maintenance period. Where the wizard selects defaults, verify the result below. Fill only necessary public certificate fields with accurate publisher information. The subject can be read from every APK. Confirm **OK**. Stop on an unexpected algorithm, chain, expiry, provider or alias.
5. Before signing, use the reviewed JDK's keytool in a private console. Set the path interactively. Enter the password only at the protected prompt. Confirm PrivateKeyEntry, chain length one, RSA size, validity, certificate algorithm and SHA-256. Store the **certificate** SHA-256 separately as the approved identity. Compare the public output privately and retain only the necessary fields.

```powershell
$store = Read-Host 'Absolute path to the owner keystore'
keytool -list -v -keystore $store -alias tunescape-release
if ($LASTEXITCODE) { throw 'Cannot confirm identity' }
```

6. Make two encrypted backups in separate physical locations, including one offline. Keep recovery instructions and password access separate from backup media. Document owner access, format, alias, expiry, fingerprint and recovery custody. Restore a copy offline, compare its certificate and prove private-key recovery by signing a private rehearsal build and verifying it. Remove working recovery copies. Test periodically and after hardware changes. Loss can end update continuity. On suspected compromise suspend uploads, isolate the machine, preserve incident evidence and review Android rotation and old-device support before taking action.

## 3. Generate the private release

Return to the wizard, choose the owner store and alias, enter the credentials locally and click **Next**. Select a fresh private destination outside the checkout and **release**. If offered, enable APK Signature Scheme v2 and v3 where supported. API 24 is the floor. Keep the existing Gradle scheme defaults when the wizard manages them. Click **Create** or **Finish**. Locate the single signed release APK from the completion notification and copy it to a new private folder as `TuneScape-Android-1.0.0.apk`. Keep the matching mapping privately. Any byte edit after signing requires a new signing and verification cycle.

## 4. Verify before handoff

In PowerShell, from that folder, use the reviewed SDK location and JDK. Copy the expected SHA-256 from the independent keytool record. The test fingerprints in this audit are invalid choices. Check the [verifier](https://developer.android.com/tools/apksigner) output and stop on warnings until reviewed.

```powershell
$tools = Join-Path (Read-Host 'Android SDK location') 'build-tools\36.0.0'
$apk = 'TuneScape-Android-1.0.0.apk'
$pin = (Read-Host 'Approved certificate SHA-256').Replace(':','').Trim()
if ($pin -notmatch '^[a-fA-F0-9]{64}$') { throw 'Invalid fingerprint' }
& "$tools\zipalign.exe" -c -P 16 4 $apk
if ($LASTEXITCODE) { throw 'Alignment failed' }
& "$tools\aapt2.exe" dump badging $apk
if ($LASTEXITCODE) { throw 'Cannot inspect package' }
$report = & "$tools\apksigner.bat" verify --Werr --verbose --print-certs $apk
if ($LASTEXITCODE) { throw 'Signature verification failed' }
$report
if ($report -notcontains 'Number of signers: 1' -or
    $report -notcontains "Signer #1 certificate SHA-256 digest: $pin" -or
    -not ($report -match '^Verified using v2 scheme .*: true$')) {
    throw 'Check signer identity and API 24 coverage'
}
$sha = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
"$sha  $apk" | Set-Content -Encoding ascii "$apk.sha256"
```

Confirm exactly `io.github.grzesiekkedzior.tunescape`, 1.0.0 (1), min 24, target 37, expected permissions and release flags before approving those bytes. Compare uncompressed paths and SHA-256 against the matching unsigned build and legal ledger. Account for signature metadata separately. Record exit codes and signer count. On a separate local copy change one payload byte and require a content integrity error from the same verifier. Keep the original read-only and recheck its hash. The file hash changes per release. The certificate fingerprint identifies the publisher across updates.

Return only the public certificate SHA-256, validity, algorithm, size, versioned tool and provider decisions, package, revision, APK hash, scheme results, backup rehearsal outcome and negative-control results. Omit private paths, identity paperwork, passwords, stores and raw logs. Hold for owner acceptance.

## 5. Updates

Increase versionCode monotonically and choose a newer compatible versionName. Reopen the APK wizard, **Choose existing**, select the same store and alias and check the pinned certificate before and after signing. Compare with the last shipped APK and test an in-place update preserving data. Debug and disposable installs have a different identity. Use an isolated profile for those tests. A rollback release needs a higher code and the same signer. Review rotation, minimum API, package registration and distribution continuity separately before changing keys.

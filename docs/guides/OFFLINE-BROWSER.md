# Bundled offline browser runtime

The installable release JAR contains the original MCEF 2.1.6 Java mod, JLayer, and a complete Windows x64 Chromium runtime. No separate MCEF installation, Chrome installation, browser service, or browser-binary download is needed on Windows x64 clients. Native DLLs cannot execute inside a ZIP: they are automatically unpacked from the JAR into the directory MCEF already uses (`mods/mcef-libraries/windows_amd64`; its development build path is also honored). This automatic cache extraction is not another user download.

The platform payload is 71 original files, 281,282,568 bytes unpacked, 124,342,132 bytes as a ZIP. It was copied from the existing locally installed MCEF runtime; cache/cookies/profiles, user data and executables from unrelated software are excluded. Runtime identity: Java-CEF a78e832f9f13c2c688caea3d04d8b84fcd238d94, CEF 116.0.27+gd8c85ac, Chromium 116.0.5845.190. This preserves the existing browser engine; it is not current system Google Chrome.

MCEF's downloader starts from its Minecraft class initializer, before normal client setup. A client-only mixin therefore intercepts `MCEFDownloader.downloadJavaCefChecksum` before the first network operation. The extractor verifies a manifest with SHA-256, file count and byte ceilings, normalizes paths, refuses traversal and output-directory redirects, writes temporary files and moves them atomically. Successful installation returns the upstream "already current" result, which also skips the archive download. Existing files are verified against the same manifest on subsequent launches.

If extraction/integrity verification fails, MCEF startup fails clearly; it does not secretly download another runtime. Unsupported client OS/architectures also fail without an external download. This artifact currently includes **Windows x64 client binaries only**. Dedicated servers do not execute this client mixin, initialize the browser, or unpack this payload, so their server OS is independent of this client payload. Browser security, proxy and TLS settings remain unchanged by this packaging.

Bundling does not add DRM support, codecs absent from the existing engine, or guarantees about website compatibility. It also does not transfer web login state to other clients; screen transport is separate.

## Notices

The release includes JCEF-BSD.txt, CEF-BSD.txt and Chromium-BSD.txt in META-INF/licenses. The full `Chromium-116-THIRD-PARTY-NOTICES.html` was extracted without modification from resource 35711 in the original runtime's resources.pak (Chromium's `licenses.py` generated credits), so the actual component notices accompany the binaries. Existing MCEF LGPL and JLayer license files remain included.

Official license sources:
- https://raw.githubusercontent.com/CinemaMod/java-cef/a78e832f9f13c2c688caea3d04d8b84fcd238d94/LICENSE.txt
- https://raw.githubusercontent.com/chromiumembedded/cef/d8c85ac/LICENSE.txt
- https://raw.githubusercontent.com/chromium/chromium/116.0.5845.190/LICENSE

## Verification performed

`tools/OfflineBrowserProbe.java` compiled/run directly with Java 21, without Minecraft or Gradle. PASS: fresh extraction of all 71 real files; cached full SHA-256 verification without reopening the archive; path traversal rejection; corrupt-file hash rejection; unsupported OS rejection without any download. First fresh extraction took about two seconds on this machine.

The packaged release was then loaded by an actual isolated Minecraft client with an empty native cache: all 71 files extracted from the JAR, MCEF initialized, a local HTML fixture rendered, local MP3 decoded, and its captured surface crossed the real local game connection to the viewer texture/projector. OneJarSmoke passed all 15 stages. Codec capability probes reported `probably` for MP3, H.264, AAC and WebM; this is not a test of DRM-protected sites. A packaged dedicated-server run passed all 52 GameTests; its class-load audit found no CustomMusic client, Minecraft client, MCEF engine or CEF classes and no native extraction. Two remote players through Porthole remain a manual acceptance test.

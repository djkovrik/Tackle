"""Prepare a disposable source copy. Run from a clean Tackle checkout."""
import argparse
from pathlib import Path
import shutil

parser = argparse.ArgumentParser()
parser.add_argument("target", choices=["desktop", "android", "android-on", "ios", "ios-on", "ios-off"])
parser.add_argument("destination", type=Path)
args = parser.parse_args()
dest = args.destination.resolve()
if Path.cwd() in dest.parents:
    parser.error("Choose a new directory outside this checkout")
dest.mkdir()
for name in ("composeApp", "shared", "iosApp", "gradle", "detekt"):
    shutil.copytree(name, dest / name, ignore=shutil.ignore_patterns(
        ".gradle", ".kotlin", "build", "local.properties", "google-services.json",
        "*.jks", "*.keystore", "xcuserdata", ".idea", ".git"))
for name in ("gradlew", "gradlew.bat", "gradle.properties", "build.gradle.kts", "settings.gradle.kts"):
    shutil.copy2(name, dest / name)


def edit(path, old, new):
    source = path.read_text(encoding="utf-8")
    if source.count(old) != 1:
        raise ValueError(f"Unexpected source in {path}")
    path.write_text(source.replace(old, new), encoding="utf-8")


app = dest / "composeApp/src"
src = dest / "shared/compose/src"
media = "kotlin/com/sedsoftware/tackle/compose/ui/media"
probe = Path(__file__).with_name("Probe.kt").read_text(encoding="utf-8")
(src / "commonMain" / media / "Probe.kt").write_text(probe.replace("VARIANT", args.target), encoding="utf-8")
if args.target == "desktop":
    (app / "desktopMain/kotlin/main.kt").write_text("""import androidx.compose.ui.window.*
import com.sedsoftware.tackle.compose.ui.media.AudioProbe
import java.io.File

fun main() {
    println(listOf("os.name", "os.arch", "java.version").map { System.getProperty(it) })
    println(System.getProperty("java.class.path").split(File.pathSeparator)
        .map { File(it).name }.filter { it.startsWith("javafx-") })
    application {
        Window(onCloseRequest = ::exitApplication, title = "M01a.1") { AudioProbe() }
    }
}
""", encoding="utf-8")
elif args.target.startswith("android"):
    edit(dest / "composeApp/build.gradle.kts", 'applicationId = "com.sedsoftware.tackle"',
         'applicationId = "com.sedsoftware.tackle.m01a1"')
    manifest = app / "androidMain/AndroidManifest.xml"
    edit(manifest, 'android:name=".TackleApp"', 'android:networkSecurityConfig="@xml/probe_network"')
    edit(manifest, 'android:name=".MainActivity"', 'android:name="com.sedsoftware.tackle.ProbeActivity"')
    config = app / "androidMain/res/xml/probe_network.xml"
    config.parent.mkdir(exist_ok=True)
    config.write_text("""<network-security-config>
    <domain-config cleartextTrafficPermitted="true">
        <domain>127.0.0.1</domain>
    </domain-config>
</network-security-config>
""", encoding="utf-8")
    (app / "androidMain/kotlin/ProbeActivity.kt").write_text("""package com.sedsoftware.tackle

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.sedsoftware.tackle.compose.ui.media.AudioProbe

class ProbeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { AudioProbe() }
    }
}
""", encoding="utf-8")
    if args.target == "android-on":
        edit(src / "androidMain" / media / "AttachmentPlayer.kt",
             "showControls = false,\n            autoPlay = false,",
             "showControls = true,\n            autoPlay = false,")
else:
    (app / "iosMain/kotlin/MainViewController.kt").write_text("""import androidx.compose.ui.window.ComposeUIViewController
import com.sedsoftware.tackle.compose.ui.media.AudioProbe
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController { AudioProbe() }
""", encoding="utf-8")
    edit(dest / "iosApp/iosApp/Info.plist", "<dict>\n\t<key>CFBundleDevelopmentRegion",
         """<dict>
    <key>NSAppTransportSecurity</key>
    <dict><key>NSAllowsLocalNetworking</key><true/></dict>
    <key>CFBundleDevelopmentRegion""")
    if args.target != "ios":
        controls = str(args.target == "ios-on").lower()
        edit(src / "iosMain" / media / "AttachmentPlayer.kt", "AudioPlayer(url, modifier)",
             """val audio = remember { AVPlayer.playerWithURL(url) }
                UIKitViewController(
                    modifier = modifier,
                    factory = {
                        AVPlayerViewController().apply {
                            player = audio
                            showsPlaybackControls = CONTROLS
                        }
                    },
                    onRelease = { it.player = null },
                    properties = UIKitInteropProperties(isNativeAccessibilityEnabled = true),
                )
                DisposableEffect(audio) {
                    onDispose {
                        audio.pause()
                        audio.replaceCurrentItemWithPlayerItem(null)
                    }
                }""".replace("CONTROLS", controls))

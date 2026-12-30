# Bouwen vanuit broncode

De geverifieerde lokale gereedschappen zijn JDK 26.0.2, Java-bronniveau 17, Android SDK 37.2, target 37, minimum 26, Build Tools 37.0.0, AGP 9.5.3 en Gradle Wrapper 9.9.4. Gebruik Linux, macOS of Windows met een compatibele JDK en de officiële Android SDK. Stel JAVA_HOME en ANDROID_HOME in en zet de command-line tools en platform-tools in PATH. Installeer de SDK-pakketten via Android Studio of de CLI volgens de SDK-licentie.

```sh
sdkmanager 'platforms;android-37.2' 'build-tools;37.0.0' 'platform-tools'
./gradlew clean
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleRelease
./gradlew :app:dependencies --configuration releaseRuntimeClasspath
# Alleen op een lege testemulator
./gradlew connectedDebugAndroidTest
```

De eerste build downloadt gereedschappen en testafhankelijkheden. De app zelf heeft geen internetmachtiging. Gebruik op Windows `gradlew.bat`.

| Bestand onder app/build/outputs/apk | Doel |
|---|---|
| debug/app-debug.apk | Door de lokale debug-sleutel ondertekend, uitsluitend voor tests |
| release/app-release-unsigned.apk | Met R8 en resource shrinking geoptimaliseerd, nog niet installeerbaar |
| androidTest/debug/app-debug-androidTest.apk | Testinstrumentatie voor de debugversie |

Beheer een permanente release-sleutel buiten Git, met een versleutelde reservekopie. Maak hem eenmalig aan en gebruik dezelfde sleutel voor updates. Laat tools wachtwoorden interactief vragen.

```sh
keytool -genkeypair -keystore /veilig/sms.jks -alias sms -keyalg RSA -keysize 4096 -validity 10000
zipalign -f -P 16 4 app/build/outputs/apk/release/app-release-unsigned.apk aligned.apk
apksigner sign --ks /veilig/sms.jks --ks-key-alias sms --out SMS-AutoResponder.apk aligned.apk
apksigner verify --verbose --print-certs SMS-AutoResponder.apk
```

De debugversie en de officiële release delen dezelfde app-ID. Android accepteert alleen updates met dezelfde sleutel. Gebruik voor tests een aparte emulator.

[Architectuur](architecture.md) · [Testplan](testing.md) · [Metingen](benchmarks.md) · [Acceptatiecriteria](acceptance.md)

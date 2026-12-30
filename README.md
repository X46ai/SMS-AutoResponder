![SMS AutoResponder](docs/banner.svg)

**Aanbevolen voor Android** · [Installeer Obtainium](https://obtainium.imranr.dev/) en [voeg SMS AutoResponder toe aan Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fadd%2Fhttps%3A%2F%2Fgithub.com%2FX46ai%2FSMS-AutoResponder). Schakel pre-releases in als je de bèta wilt ontvangen. Obtainium volgt de ondertekende APK’s op GitHub. Google Play Protect of je toestel kan installatie of sms-rechten beperken, ook via Obtainium.

<img src="docs/home.png" width="31%" alt="Hoofdscherm"> <img src="docs/rules.png" width="31%" alt="Automatiseringsregels"> <img src="docs/settings.png" width="31%" alt="Instellingen">

*Android 8-emulator met voorbeeldgegevens.*

## Bediening in 1.2 bèta

Op Home wissel je tussen **Altijd** en **Deze maand**. Ontvangen, Verzonden en Mislukt tellen de bewaarde logboekregels. Ontvangen registreert vanaf deze bèta één gebeurtenis per unieke binnenkomende sms bij actieve automatisering, zonder tekst of nummer. De wachtrij toont alleen het aantal openstaande verzendingen.

Tik op een regel om te bewerken, dupliceren of verwijderen. Houd in de prioriteitsweergave een kaart vast en sleep naar de gewenste positie. Onder **Meer** staan onder andere simulatie, wachtrij en diagnostiek. De themaknop wisselt tussen systeem, licht en donker.

SMS AutoResponder koppelt een inkomende sms aan een vaste actie op Android 8.0 of hoger. De app werkt lokaal met Java, native Views, SQLite en de sms-functie van het toestel. Er is geen account, root, wifi of mobiel internet nodig. Voor echte sms-verzending zijn een geschikte SIM, sms-dienst en bereik vereist. De provider kan per sms-deel kosten rekenen.



## Een eerste regel

1. Open **Regels → Regel toevoegen**. Kies een naam en vul als zoektekst `ALARM ACTIEF` in. Kies **Bevat** en laat hoofdlettergevoeligheid en afzenderfilter uit.
2. Vul een eigen gecontroleerd bestemmingsnummer en de vaste tekst `Alarm ontvangen` in. Activeer de regel en ga terug. Geldige wijzigingen worden automatisch bewaard. Een gewijzigde actieve regel blijft uit tijdens het bewerken en wordt bij teruggaan weer actief. Laat de algemene schakelaar voorlopig uit.
3. Open **Regels testen**. Probeer `Installatie 04 - ALARM ACTIEF - Zone 2` met twee verschillende afzenders. De simulatie toont overeenkomsten en waarom een verzending eventueel wordt overgeslagen. De optionele SIM-ID simuleert beschikbaarheid van een abonnement. Er wordt niets verzonden of gereserveerd.
4. Controleer het nummer, de uitgaande SIM, sms-kosten en limieten. Geef de gevraagde sms-rechten en zet automatisering bewust aan.
5. Controleer **Logboek**, **Wachtrij** en **Diagnostiek**. Een verzendbevestiging bewijst geen aflevering.

Iedere afzender kan standaard een regel activeren. Afzenders en inhoud kunnen worden vervalst. Gebruik deze app nooit als enige beveiliging van een deur, machine, alarmsysteem of andere kritieke toepassing.

## Regels en veiligheid

De vijf methoden zijn bevat, exact, begint met, eindigt met en [begrensde regex](docs/architecture.md). Een lege zoektekst is ongeldig. Een numeriek afzenderfilter vergelijkt cijfers en een eventuele plus na het verwijderen van opmaak. Schrijf internationale nummers consequent. Een afzendernaam wordt hoofdletterongevoelig vergeleken.

Lagere prioriteitsgetallen gaan voor. Een gelijke prioriteit wordt geordend op interne ID. De naamsortering verandert alleen de weergave. Standaard loopt iedere passende actieve regel eenmaal. In de eerste-modus stopt de selectie bij de eerste overeenkomst, ook als de veiligheidscontrole verzending blokkeert. De uitgaande tekst is uitsluitend de opgeslagen tekst.

- De voortschrijdende standaardlimieten zijn 5, 30 en 100 **sms-delen** per minuut, uur en 24 uur. Ook pogingen die mislukken verbruiken budget. Overschrijding blokkeert de actie.
- Een regel kan een wachttijd in seconden hebben. De app waarschuwt voor zelfactivering en blokkeert herkenbare terugkerende sms-echo’s. Andere automatische systemen kunnen alsnog lussen veroorzaken.
- Standaard maximaal vier pogingen, met 1, 5 en 15 minuten extra wachttijd bij bewezen tijdelijke fouten. Android kan deze uitstellen. Bij een onzekere uitkomst nooit blind opnieuw versturen.
- Bewerken, deactiveren of verwijderen annuleert de wachtende acties van de regel. Globaal uitschakelen of regels of instellingen importeren annuleert alle nog niet aangevraagde automatische verzendingen. Aan Android overgedragen sms-berichten zijn niet terug te halen.
- Kies de standaard sms-SIM of verleen onder Instellingen toegang tot de telefoonstatus en selecteer een specifiek abonnement. Controleer dit na een SIM-wissel of import. Bij een ongeldige keuze wordt geen alternatieve SIM gebruikt.

## Installatie

Download de [ondertekende APK van GitHub Releases](https://github.com/X46ai/SMS-AutoResponder/releases/latest). Controleer de SHA-256 met het bijbehorende bestand.


Gebruik een vertrouwde, ondertekende APK. Controleer de SHA-256 en de uitgever met `apksigner verify --print-certs bestand.apk`. Open de APK op het toestel en geef alleen de gebruikte installer zo nodig toestemming om apps te installeren. Met ADB kan ook `adb install -r app/build/outputs/apk/debug/app-debug.apk` worden gebruikt op een eigen testtoestel.

De app vraagt RECEIVE_SMS en SEND_SMS bij activering, optioneel READ_PHONE_STATE voor de SIM-lijst. RECEIVE_BOOT_COMPLETED ondersteunt herstel en persistente jobs. Android 10 en hoger kunnen sms-rechten beperken tot door de installer toegestane apps. Een runtimeverzoek kan dat niet opheffen. Zie [platformbeperkingen](docs/limitations.md). De app vraagt geen standaard-smsrol.

## Langdurig gebruik

Open **Meer → Diagnostiek** voor ontbrekende rechten en het Android-beheer van ongebruikte apps. Alleen de gebruiker of een bevoegde installer kan [automatische intrekking](https://github.com/aosp-mirror/platform_frameworks_base/blob/main/core/java/android/content/pm/PackageManager.java) aanpassen. Controleer deze instelling als je de app zelden opent.

Android geeft [geplande taken](https://github.com/aosp-mirror/platform_frameworks_base/blob/main/apex/jobscheduler/framework/java/android/app/job/JobInfo.java) een minimale wachttijd. Er bestaat geen vaste tijd waarna een batterijuitzondering nodig is. Bij ingestelde wachttijden vanaf één minuut toont de app bij actieve optimalisatie een melding. Alleen geplande herhaalpogingen kunnen hierdoor later plaatsvinden. De wachttijd tussen activaties wordt bij ontvangst gecontroleerd en vereist geen achtergrondtaak.

## Bouwen vanuit broncode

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

De eerste build downloadt gereedschappen en testafhankelijkheden. De app zelf heeft geen internetmachtiging. Gebruik op Windows `gradlew.bat`. De cloudomgeving gebruikt `. /workspace/use-android` voor activatie.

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

De release- en debugversies delen hun application ID. Android weigert een update met een andere sleutel. Exporteer eerst relevante instellingen als herinstallatie nodig is. JSON-export is onversleuteld. Gebruik een vertrouwde lokale map. Bij import kan de gebruiker regels aanvullen of vervangen. Kies bij export en import afzonderlijk regels, instellingen en logboek. Het logboek bevat ook eventuele opgeslagen berichtinhoud. Actieve regels herstellen vereist bevestiging. Controleer bij import de SIM en de kosten. Zie [JSON-formaat](docs/json.md) voor de limiet van 8 MiB en de gegevens die lokaal blijven.

## Achtergrond en onderhoud

De systeemuitzending SMS_RECEIVED activeert de manifestreceiver. Er draait geen permanente service en er wordt niet gepolld. De app vraagt geen batterijvrijstelling. Na geforceerd stoppen is heropening nodig. Doze kan jobs uitstellen. Direct Boot is optioneel en Android kan sms tot na ontgrendeling vasthouden.

Het project heeft één appmodule. De Java-packages verdelen schermen, ontvangst, beslissingen, radio, wachtrij, opslag en back-ups. De GitHub Actions-workflow bouwt, test, controleert lint en archiveert APK’s en rapporten. De app heeft geen externe productieafhankelijkheden. F-Droid-publicatie vereist nog een gecontroleerd bouwrecept en beoordeling. Er is geen winkelpublicatie uitgevoerd.

- [Architectuur, database en statusovergangen](docs/architecture.md)
- [JSON-bestandsformaat](docs/json.md)
- [Praktijktests](docs/testing.md) en [metingen](docs/benchmarks.md)
- [Bekende beperkingen](docs/limitations.md) en [acceptatie](docs/acceptance.md)
- [Privacy](PRIVACY.md), [beveiliging](SECURITY.md), [wijzigingen](CHANGELOG.md) en [MIT-licentie](LICENSE)

## Herkomst van releases

Versie [1.0.0](https://github.com/X46ai/SMS-AutoResponder/releases/tag/v1.0.0) is lokaal ondertekend en daarna gepubliceerd. [Verify original APK](https://github.com/X46ai/SMS-AutoResponder/actions/workflows/verify.yml) bouwt commit `9623d540cef2f077e1b74f1936b6ee6a2f9767f1` opnieuw, downloadt de gepubliceerde APK en controleert de SHA-256, Android-handtekening en het certificaat. Daarna vergelijkt het alle uitgepakte bestanden behalve de drie v1-handtekeningbestanden. ZIP-metadata en de aparte Android-handtekeningblokken vallen buiten de inhoudsvergelijking. Dit is een controle achteraf.

Voor nieuwe versies gebruikt de workflow op tags zoals `v1.0.1` de broncode van de tag. Verhoog eerst versionCode en versionName. Beperk het maken van releasetags en het wijzigen van workflows tot vertrouwde beheerders. Controleer de commit voordat je tagt. De publicatiestap vereist twee Actions Secrets voor de oorspronkelijke PKCS12-sleutel.

| Secret | Inhoud |
|---|---|
| KEYSTORE_BASE64 | Base64 van de volledige PKCS12 |
| KEYSTORE_PASSWORD | Gedeeld wachtwoord voor de keystore en de sleutel met alias `sms` |

Bewaar een afzonderlijke versleutelde back-up. GitHub Secrets kunnen niet worden teruggelezen. Gradle, tests en lint draaien in een aparte job zonder de sleutel. Publicatie vereist een overeenkomende versie en hetzelfde ondertekeningscertificaat als 1.0.0. SHA-256 van het certificaat is `3e459d2ddf11d0e313d3543321871300e5ef8a31236264d1c9f7027644a42b5e`.

Controleer voor toekomstige releases ook de door GitHub ondertekende herkomstverklaring en de daarin vermelde commit en workflow.

```sh
gh attestation verify SMS-AutoResponder-1.0.1.apk --repo X46ai/SMS-AutoResponder
```

# Oplevering 1.0.0

De werkende bouwomgeving gebruikt Oracle JDK 26.0.2, Java 17-broncode, Android SDK 37.2, Build Tools 37.0.0, Platform Tools 37.0.4, AGP 9.5.3, Gradle 9.9.4 en de Android Emulator 37.3.10. Het project staat in de root van de bestaande repository. Er is één appmodule. De MIT-licentie geldt voor de appcode. De meegeleverde Gradle Wrapper valt onder de eigen licentie van Gradle.

## Uitgevoerde controles

- De schone gecombineerde opdracht `./gradlew clean assembleDebug testDebugUnitTest lintDebug assembleRelease :app:dependencies --configuration releaseRuntimeClasspath` slaagde. De dependencyrapportage van releaseRuntimeClasspath is leeg. JUnit 4.13.2 en org.json 20261213 worden alleen lokaal in de JVM-tests gebruikt.
- Het Java-rapport bevat 19 geslaagde tests, nul overgeslagen en nul fouten. Lint debug meldt geen problemen. Ook de releasecontrole lintVitalRelease slaagde. AGP waarschuwt dat de opt-out voor ingebouwde Kotlin-compilatie verdwijnt in AGP 10. De huidige APK bevat geen Kotlin-runtime.
- De laatste `ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest lintDebug` draaide op AOSP Android 8.0 x86_64, API 26. Het verse XML-rapport bevat 15 geslaagde tests, nul overgeslagen en nul fouten. De eerste installatiepoging op een al geïnstalleerde APK leverde nul tests en is buiten dit totaal gehouden. De fout verdween met een lege emulatorinstallatie.
- Handmatig via ADB op dezelfde AVD zijn dashboard, regellijst en editor geopend. Drie door de emulator gesimuleerde sms-berichten bereikten de beschermde receiver met automatisering uit en alleen RECEIVE_SMS toegekend. Bij het derde bericht was de app na TERM aantoonbaar uit het geheugen en startte Android een nieuw proces. Het opgeslagen ontvangsttijdstip vernieuwde iedere keer. Zowel de wachtrij als de tabel voor berichtinhoud bleven leeg. Er is geen echte sms verzonden.
- De tweede AVD gebruikt de officiële Android 17-image 37.2. Zie de aanvullende apparaatresultaten hieronder.
- De ondertekende debug-APK en ongetekende release-APK staan onder app/build/outputs/apk. Zie [metingen](benchmarks.md) voor de exacte bestanden, formaten, hashes en beperkingen.

## Status per criterium

**Gecontroleerd** betekent dat de genoemde concrete controle is uitgevoerd. **Gesimuleerd** betekent dat radio, berichten of callbacks via testinvoer zijn beoordeeld. **Gedeeltelijk** betekent dat code aanwezig is en ten minste één aanvullende praktijktest nodig blijft.

| Nr. | Criterium | Status en bewijs |
|---:|---|---|
| 1 | Java en XML | Gecontroleerd in broncode en build |
| 2 | Geen Kotlin | Gecontroleerd in broncode en releaseafhankelijkheden |
| 3 | Compilatie | Gecontroleerd voor debug en release |
| 4 | Regelbeheer | Gedeeltelijk. Opslag en editor gecontroleerd, niet alle UI-handelingen doorlopen |
| 5 | Individuele activatie | Gecontroleerd met engine en database |
| 6 | Hoofdschakelaar | Gecontroleerd met instelling, uitschakeling en annulering |
| 7 | Gedeeltelijke zoektekst | Gecontroleerd met Java-test en Android-parser |
| 8 | Wisselende afzender | Gecontroleerd met Java-test en emulatorontvangst |
| 9 | Afzonderlijke bestemming | Gesimuleerd met vaste uitgaande tekst en gecontroleerd nummer |
| 10 | Zoekmethoden | Gecontroleerd met vijf methoden en ongeldige invoer |
| 11 | Meerdere regels | Gecontroleerd voor prioriteit, alle en eerste |
| 12 | Multipart | Gesimuleerd met twee PDU’s en afzonderlijke uitgaande segmentstatussen |
| 13 | Unicode | Gecontroleerd in engine en UCS-2-PDU’s |
| 14 | Verzendstatus | Gesimuleerd met callbacks, tijdsoverschrijding en deelresultaten |
| 15 | Persistente wachtrij | Gecontroleerd na heropening van de database |
| 16 | Begrensde retries | Gesimuleerd met tijdelijke fouten, uitgestelde poging en oud token |
| 17 | Dubbelen | Gecontroleerd met herhaalde fingerprint en unieke constraints |
| 18 | Limieten | Gecontroleerd met segmentbudgetten, herhalingen en cooldown |
| 19 | Lussen | Gesimuleerd met terugkerende echo. Andere systemen blijven onvoorspelbaar |
| 20 | Geen permanent proces | Gecontroleerd met procesbeëindiging en nieuwe broadcast |
| 21 | Geen foreground service | Gecontroleerd in manifest en code |
| 22 | Geen permanente notificatie | Gecontroleerd in code |
| 23 | Geen polling | Gecontroleerd in code. Alleen gebeurtenissen en eenmalige jobs |
| 24 | Geen batterijvrijstelling | Gecontroleerd in release-manifest |
| 25 | Geen internetmachtiging | Gecontroleerd met aapt2 |
| 26 | Geen tracking | Gecontroleerd in broncode en afhankelijkheden |
| 27 | Geen onnodige runtimebibliotheken | Gecontroleerd met releaseRuntimeClasspath |
| 28 | Logboek | Gedeeltelijk. Database gebruikt, filters en retentie nog handmatig te controleren |
| 29 | Simulatie | Gecontroleerd met alleen-lezen preview en lege outbox |
| 30 | JSON | Gecontroleerd met roundtrip, ongeldige invoer, transacties en samenvoegen. Documentkiezer niet volledig doorlopen |
| 31 | Dual-sim | Gedeeltelijk. Fysieke abonnementen en wisselingen niet getest |
| 32 | Herstart en Direct Boot | Gedeeltelijk. Opslagovergang heen en terug na ontgrendeling getest. Vergrendelde boot en provider nog open |
| 33 | Nederlands en Engels | Gedeeltelijk. Resources en lint gecontroleerd, Engelstalige schermen geopend |
| 34 | Thema’s | Gedeeltelijk. Dag-, nacht- en systeemkeuze aanwezig, visuele controle licht |
| 35 | Automatische tests | Gecontroleerd met JVM en native instrumentatie |
| 36 | Documentatie | README, protocol, schema’s, beperkingen, meetrapport en beveiligingsdocumenten aanwezig |
| 37 | MIT | LICENSE aanwezig |
| 38 | Geen pincode | Gecontroleerd in broncode |
| 39 | Onbevestigde onderdelen | Vastgelegd in dit rapport en het praktijkplan |
| 40 | Geen essentiële placeholders | Broncode gecontroleerd. De fake radio staat alleen in androidTest |

## Afwijkingen en open controles

De schermen gebruiken één Activity en herbruikbare XML-layouts met dynamisch toegevoegde native Views. De sent- en delivery-events delen één privéreceiver. Het regex-dialect is begrensd. Direct Boot verplaatst alleen de operationele database en laat historische inhoud, logboeken en inactieve regelteksten in gebruikersopslag. De tests controleren deze scheiding na ontgrendeling.

De release van SMS AutoResponder 1.0.0 is ondertekend en geverifieerd met APK Signature Scheme v2 en v3. Na de naamswijziging zijn beide builds, de 19 JVM-tests en lint opnieuw uitgevoerd. De apparaattests dateren van vóór de naamswijziging. Er is geen fysieke radiotest uitgevoerd. De 24-, 48- en 72-uursproeven, energiemetingen, providerstatussen, fabrikantvarianten, echte netwerkwissels, herstart vóór ontgrendeling en dual-sim staan open. Zie [testplan](testing.md). De meetwaarden zijn geen garantie voor andere apparaten.

## Aanvullende apparaatresultaten

Android 17 (API 37, image 37.2 revision 8, x86_64) is niet gevalideerd. Op deze cloudmachine ontbreekt /dev/kvm. De emulator accepteerde software-emulatie met TCG, maar de Android-watchdog beëindigde system_server tijdens de systeemstart na 180 seconden blokkering van de hoofdthread. Geen appcode of instrumentatietest werd op deze AVD uitgevoerd. Gebruik een KVM-host of een fysiek Android 17-toestel voor de ontbrekende controle. De CI-matrix omvat dit doel. De CI-workflow is lokaal als bestand gecontroleerd en nog niet op GitHub uitgevoerd.

De twee laatste schone offline builds gebruikten dezelfde broncode en Gradle-cache in verschillende mappen. Zowel de debug- als de ongetekende releasebestanden waren byte-identiek. De laatste wijziging na de API 26-suite verwijderde uitsluitend de Git-revisie uit het releasepakket. De uitgebreide Android-opslagtest controleerde ook de scheiding van inactieve regels, historie en afsluitende berichtgegevens. De handmatige ontvangsten en schermbeelden dateren van vóór die uitbreiding.

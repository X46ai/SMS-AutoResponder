# Testprotocol

## Reproduceerbaar testen

Bouw de app volgens de README. Gebruik een lege x86_64-AVD met een AOSP-image, zonder simkaart of sms-rechten, op API 26 en de recentste stabiele release. Test voor distributie eveneens op 28, 29, 30, 31, 33, 34, 35 en 36. Noteer image, build, regio, tijd, fabrikant en instelling per uitvoering.

```sh
sdkmanager emulator 'system-images;android-26;default;x86_64'
echo no | avdmanager create avd -n sms -k 'system-images;android-26;default;x86_64'
emulator @sms -no-snapshot -no-audio
# In een tweede terminal
adb devices
adb shell getprop sys.boot_completed
./gradlew testDebugUnitTest lintDebug connectedDebugAndroidTest
```

Wacht op bootwaarde 1. Gebruik ANDROID_SERIAL om een emulator te kiezen. De runner installeert en verwijdert pakketten. Gebruik daarvoor nooit een telefoon met bestaande gegevens. Bij een al geïnstalleerde debugversie kan installatie mislukken. Controleer altijd de verse XML-bestanden onder app/build/test-results/testDebugUnitTest en app/build/outputs/androidTest-results/connected/debug. Een groen Gradle-resultaat met nul tests telt niet.

De lokale Java-tests behandelen de matcher, invoer, Unicode, prioriteit, cooldown, nummercontrole, grenzen, fingerprints, statussen en JSON. De native Instrumentation-suite gebruikt een geïsoleerde database en een Fake die de radioaanroep overschrijft. Testberichten voor de parser zijn geconstrueerde UCS-2-PDU’s. Er is geen testcode in de productie-APK. De opslagtest vereist een verse installatie en verplaatst de database in beide richtingen na ontgrendeling.

## Systeemreceiver zonder verzendkosten

Installeer op een lege emulator uitsluitend de debug-APK. Open het dashboard eenmaal. Laat de automatisering uit en verleen alleen RECEIVE_SMS.

```sh
adb shell pm grant org.smsautomation.app android.permission.RECEIVE_SMS
adb emu sms send 15555210000 "Installatie 04 ALARM ACTIEF Zone 2"
adb shell input keyevent 3
adb shell am kill org.smsautomation.app
adb shell pidof org.smsautomation.app
adb emu sms send 15555210002 "achtergrondtest"
```

Verifieer afzonderlijk dat het proces echt is verdwenen. Gebruik zo nodig op de eigen debug-emulator een gerichte TERM via run-as. Controleer dat de laatste ontvangst in Diagnostiek verandert, terwijl acties en wachtrij leeg blijven. Een draaiende Activity op de voorgrond kan am kill verhinderen. Gebruik geen onbeveiligde nep-broadcast als vervanging voor de beschermde Android-uitzending.

## Praktijkmatrix

Gebruik voor een end-to-end proef alleen eigen testnummers, expliciete toestemming en een afgesproken kostenlimiet. Gebruik een onafhankelijke bron en een onafhankelijk ontvangend toestel. Schakel terugantwoorddiensten uit. Begin met één segment en één regel. Noteer apart netwerktijd, ontvangst, aanvraag, verzendbevestiging en aflevering.

| Scenario | Stappen en verwacht resultaat |
|---|---|
| Regelbeheer | Maak twee regels aan, dupliceer, wijzig volgorde, schakel uit en verwijder met bevestiging. Heropen en controleer blijvende toestand. |
| Inhoud | Wissel afzender en hoofdletters. Splits ALARM ACTIEF over segmenten. Test emoji en herhaalde tekst. Verwacht één uitvoering per passende regel. |
| Meerdere regels | Vergelijk alle met alleen eerste, inclusief een eerste regel in cooldown. Controleer limieten bij een gelijktijdige burst. |
| Lange verzending | Forceer meerdere GSM-7- en Unicode-segmenten. Vergelijk segmentindicatie, providerkosten en callbacks. Een gedeeltelijke fout mag geen volledige automatische herhaling geven. |
| Rust | Test na 24, 48 en 72 uur met scherm uit en vergrendeld, zonder wifi en mobiele data, met sms-bereik. Meet batterijverschil met en zonder automatisering. |
| Achtergrond | Herhaal vanuit recente apps verwijderd, met door het systeem beëindigd proces, met batterijbesparing en in App Standby. Documenteer gemiste en vertraagde berichten per fabrikant. |
| Doze | Gebruik op een testtoestel adb shell dumpsys battery unplug en adb shell dumpsys deviceidle force-idle. Controleer directe verwerking en uitgestelde jobs. Herstel met dumpsys deviceidle unforce en dumpsys battery reset. |
| App Standby | Gebruik adb shell am set-inactive org.smsautomation.app true en herstel daarna met false. Controleer of jobs worden uitgesteld. |
| Force stop | Gebruik am force-stop, controleer dat werking niet wordt verondersteld. Heropen en test met een nieuw bericht. |
| Herstart | Herstart met en zonder Direct Boot, met schermvergrendeling en optioneel SIM-pincode. Test vóór en na eerste ontgrendeling. Controleer op dubbele acties en hervatte jobs. |
| Rechten | Weiger, verleen en trek rechten in. Heropen. Er mag geen aanvraag plaatsvinden zonder rechten. Controleer begeleidende diagnostiek. |
| Tijdelijke fouten | Simuleer radio uit, geen service en tijdelijk bereikverlies. Kijk of alleen veilige pogingen opnieuw worden ingepland en limieten blijven gelden. |
| Procesverlies | Stop tijdens overdracht of verwijder gesimuleerde callback. Verwacht onzeker na de deadline, geen automatische herhaling. |
| Klok | Verplaats datum vooruit en terug. Test herstart en cooldown. Controleer dat geen extra segmentbudget ontstaat door een wijziging binnen dezelfde boot. |
| Dual-sim | Wissel standaard-SIM en verwijder specifiek gekozen kaart. Geen stilzwijgend alternatief. Controleer abonnementsnaam en foutlog. |
| Import | Test toevoegen, vervangen, annuleren, dubbele regels, onbekende schema’s en afgebroken bestanden. Controleer dat een fout geen half toegepaste import achterlaat. |
| Toegankelijkheid | Controleer NL en EN, rotatie, grote tekst, TalkBack, lichte en donkere modus, navigatiegebaren en toetsenbord. |
| Fabrikanten | Herhaal rust-, herstart- en permissietests op Samsung, Xiaomi, OnePlus, Oppo en Huawei met fabrieksinstellingen. Noteer welke handmatige aanpassing werkelijk nodig bleek. |

De praktijkscenario’s zijn een testplan. Alleen de expliciet gerapporteerde resultaten in het acceptatieoverzicht gelden als uitgevoerd. Echte SIM-wissels, tarieven, providerbevestigingen, fabrikantbeleid en batterijverbruik vereisen fysieke apparaten.

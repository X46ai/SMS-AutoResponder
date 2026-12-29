# Meetrapport

## SMS AutoResponder 1.0.0

Ondertekende release van 78.600 bytes. SHA-256 `60f4ab1ae137978ad3284bc13d425035739ef6f91a56909ae1b600bbc2beb709`.

## Bouwresultaten vóór de naamswijziging

Twee schone lokale Gradle-builds van versie 1.0.0, Linux x86_64, JDK 26.0.2, AGP 9.5.3, Gradle 9.9.4 en SDK 37.2. Gemeten bestandsgrootten via stat, zonder aanvullende compressie.

| Build | Bytes | SHA-256 |
|---|---:|---|
| Ondertekende debug | 143.191 | 3170c9c368860d6f04f2e924d5a073b4f60643a3fb6f602c9475e1f1f5ec60a8 |
| Ongetekende release | 64.635 | cdf2e167a427a0547681e43016a0f71be5cfa6ecff3e3c6da745154ef8debdae |

De debughandtekening is met apksigner verify gecontroleerd. De release gebruikt R8 en resource shrinking. Een uiteindelijke ondertekende release wordt groter. Een nieuwe debugsleutel verandert de hash. Met dezelfde sleutel en gevulde lokale dependencycache leverden de checkout en de afzonderlijke broncodemap zonder Git byte-identieke APK’s op, gecontroleerd met cmp en SHA-256. De release laat Git-revisiemetadata weg.

## Lokale regelengine

Eén proces op dezelfde Linux-cloudmachine, vier CPU-cores beschikbaar, HotSpot JDK 26.0.2, Java 17-bytecode. Geen Android-runtime. Per omvang 25 opwarmbatches en 101 meetbatches met System.nanoTime. Iedere batch verwerkt 10.000 regels verdeeld over herhaalde scans van dezelfde lijst. Hoofdletterongevoelig bevat, laatste regel passend, alle overeenkomsten. Mediaan en p95 betreffen het gemiddelde per scan binnen een batch.

| Regels | Scans per batch | Mediaan per scan | p95 |
|---:|---:|---:|---:|
| 1 | 10.000 | 70 ns | 110 ns |
| 10 | 1.000 | 936 ns | 1.585 ns |
| 100 | 100 | 7.208 ns | 11.574 ns |
| 1.000 | 10 | 68.577 ns | 80.700 ns |

```sh
mkdir -p build/bench
javac --release 17 -d build/bench app/src/main/java/org/smsautomation/app/engine/*.java tools/RuleBenchmark.java
java -cp build/bench RuleBenchmark
```

Dit is een microbenchmark met vooraf aangemaakte regels en een warm JVM-proces. De emulator draaide gelijktijdig. SQLite, PDU-parsing, Android-processtart, complexere patronen en netwerk zijn uitgesloten.

## Android 8.0, AOSP x86_64, software-emulatie

Eén koude dashboardstart met de debug-APK vóór de extra scheiding van historische Direct Boot-gegevens via adb shell am start -W leverde TotalTime 6346 ms. Eén dumpsys meminfo-meting met het dashboard open na een gesimuleerde ontvangst leverde TOTAL PSS 16.722 KiB. De verse operationele database was 90.112 bytes na de eerste ontvangst met automatisering uit. Deze metingen betreffen een bijzonder trage emulator zonder KVM. Er is geen onderbouwde voorspelling voor telefoons.

Nog niet gemeten zijn de koude receiververtraging, actieve CPU en piek-RAM tijdens sms-verwerking, langere rustbelasting, loggroei, energieverbruik en netwerkvertraging. Meet deze op een representatieve telefoon met Perfetto, dumpsys meminfo, batterystats en herhaalde databasemetingen. Vergelijk identieke invoer met en zonder automatisering en rapporteer spreiding en gemiste berichten apart.

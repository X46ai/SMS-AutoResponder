# JSON-uitwisseling, schema 2

Een UTF-8-object met gehele getallen, strings en echte booleans. De app opent bestanden via de Android-documentkiezer, met voorkeur voor lokale providers. De maximale bestandsgrootte is 8 MiB en de maximale nestdiepte acht. Objecten met dubbele sleutels, onbekende schemaversies of ontbrekende of verkeerd getypeerde regel- en instellingsvelden worden geweigerd. Kies minstens één onderdeel uit rules, settings en log. Schema 1 wordt nog ingelezen, inclusief eventueel logboek.

```json
{
  "schema": 2,
  "settings": {
    "first": false, "mode": 0, "sensitive": false, "sim": -1,
    "cooldown": 0, "retry": true, "attempts": 4, "delays": "1,5,15",
    "minute": 5, "hour": 30, "day": 100,
    "logging": true, "content": false, "retention": 31
  },
  "rules": [{
    "name": "Voorbeeld", "query": "ALARM ACTIEF", "number": "+31600000001",
    "body": "Alarm ontvangen", "active": false, "mode": 0,
    "sensitive": false, "priority": 0, "sender": "", "sim": -1,
    "cooldown": 0, "premium": false
  }]
}
```

- mode 0–4 staat voor bevat, exact, begint met, eindigt met en regex. Lege sender schakelt filtering uit. Een SIM van -1 volgt de systeemkeuze. Andere waarden zijn apparaatspecifieke subscription-ID’s.
- cooldown is 0–2.592.000 seconden. attempts telt de eerste poging mee en ligt tussen 1 en 10. delays bevat één tot negen door komma’s gescheiden intervallen van elk 1–1.440 minuten. Geef minstens één interval per geplande herhaling op.
- Limieten zijn positief en niet-afnemend, met maxima 60, 500 en 2.000. retention is een positief geheel aantal dagen. Naam en afzender hebben maximaal 256 tekens, zoektekst en bericht 8.192, regex 512.
- Bij rules bevat history per regel in dezelfde volgorde created, modified, last (Unix-milliseconden) en runs. Lokale ID’s worden opnieuw aangemaakt. Toevoegen slaat bestaande identieke regels over, ongeacht prioriteit of actieve status. Voor het herstellen van actieve regels is toestemming nodig. Risiconummers vereisen afzonderlijke activering.
- Naast settings bevat ui de velden theme (0 systeem, 1 licht, 2 donker), monthly, direct en enabled (booleans). Automatisering opnieuw activeren vereist sms-rechten en bevestiging.
- log bevat id, ts, kind, name, dest, status, error en attempt als strings. transcript bevat opgeslagen inhoud met ts in milliseconden, sender en body. Bij toevoegen kunnen gebeurtenissen dubbel verschijnen. Vervangen wist alleen de geselecteerde verzamelingen. De ingestelde bewaartermijn geldt ook voor herstelde historie.
- Android-machtigingen, wachtrij, pogingen, ontvangstvingerafdrukken en veiligheidsbudgetten blijven toestelgebonden. Een import kan geen verzending inplannen. Gebruik een vertrouwde lokale map voor dit onversleutelde bestand.

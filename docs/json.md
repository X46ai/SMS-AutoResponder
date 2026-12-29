# JSON-uitwisseling, schema 1

Een UTF-8-object met gehele getallen, strings en echte booleans. De app opent bestanden via de Android-documentkiezer, met voorkeur voor lokale providers. De maximale bestandsgrootte is 8 MiB en de maximale nestdiepte acht. Objecten met dubbele sleutels, onbekende schemaversies of ontbrekende of verkeerd getypeerde regel- en instellingsvelden worden geweigerd. Gebruik alle velden uit het voorbeeld.

```json
{
  "schema": 1,
  "settings": {
    "first": false, "mode": 0, "sensitive": false, "sim": -1,
    "cooldown": 0, "retry": true, "attempts": 4, "delays": "1,5,15",
    "minute": 5, "hour": 30, "day": 100,
    "logging": true, "content": false, "retention": 30, "records": 10000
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
- Limieten zijn positief en niet-afnemend, met maxima 60, 500 en 2.000. retention is 1–365 dagen en records is 1–100.000. Naam en afzender hebben maximaal 256 tekens, zoektekst en bericht 8.192, regex 512.
- Het optionele veld log bevat gebeurtenisrecords met id, ts, kind, name, dest, status, error en attempt als strings. Exports omvatten geen ruwe transcripties, geplande acties of geheime sleutels.
- Het voorbeeld is uitsluitend testdata. Controleer het bestemmingsnummer zelf. De waarde premium kan geen toestemming verlenen voor activering van een geïmporteerd risiconummer. De editor vraagt opnieuw toestemming.
- Bij toevoegen vergelijkt de app de gevalideerde regel inclusief de naam, zonder prioriteit en actieve status. Bij vervangen begint de vergelijking met een lege verzameling. Regels krijgen nieuwe lokale ID’s. Beide modi passen de instellingen aan en zetten automatisering, nieuwe regels en uitgebreide logging uit. De algemene SIM-keuze gaat terug naar de systeemstandaard. Een expliciete SIM per regel vereist hercontrole. Thema en Direct Boot blijven lokaal. De import negeert logregels en onbekende extra onderdelen op hoofdniveau. Bevestiging voert alle operationele wijzigingen in één transactie uit.

![SMS AutoResponder](docs/banner.svg)

**SMS AutoResponder** stuurt automatisch een vaste sms naar een nummer dat je zelf kiest zodra een inkomend bericht aan een regel voldoet. Zo kun je bij de tekst `ALARM ACTIEF` bijvoorbeeld `Alarm ontvangen` naar een collega laten sturen.

De app werkt lokaal op Android 8.0 en hoger, zonder account, internetverbinding of advertenties.

## Installeren

**Aanbevolen voor automatische updates** · [Download Obtainium via GitHub](https://github.com/ImranR98/Obtainium/releases/latest). Kies in Obtainium **App toevoegen** en plak deze GitHub-link als bron.

```text
https://github.com/X46ai/SMS-AutoResponder
```

Schakel *pre-releases* in als je ook bèta’s wilt ontvangen.

**Rechtstreeks downloaden** · [Stabiele APK](https://github.com/X46ai/SMS-AutoResponder/releases/latest) · [Alle releases en bèta’s](https://github.com/X46ai/SMS-AutoResponder/releases)

Android of Google Play Protect kan installatie of sms-rechten beperken, ook via Obtainium.

## Zo werkt het

<img src="docs/home.png" width="31%" alt="Hoofdscherm met actieve automatisering"> <img src="docs/rules.png" width="31%" alt="Twee actieve sms-regels"> <img src="docs/settings.png" width="31%" alt="Instellingen met automatisering en verwerking vóór de eerste ontgrendeling ingeschakeld">

*Versie 1.2 met voorbeeldgegevens. Bij een nieuwe installatie staat automatisering uit.*

1. Voeg onder **Regels** een zoektekst, bestemmingsnummer en uitgaand bericht toe. Standaard kan iedere afzender de regel activeren. Je kunt ook één afzender kiezen.
2. Probeer de regel via **Meer → Regels testen**. De test verstuurt geen sms.
3. Controleer het nummer en de uitgaande SIM. Activeer de regel, geef toestemming voor het ontvangen en versturen van sms en zet automatisering aan op het hoofdscherm.

De app verstuurt alleen je vooraf ingestelde tekst. Je provider kan per sms-deel kosten rekenen. Standaard gelden limieten van 5 delen per minuut, 30 per uur en 100 per dag.

## Goed om te weten

- **Achtergrondwerking** · Android activeert de app automatisch wanneer een sms binnenkomt, ook wanneer de app gesloten is. Alleen na handmatig geforceerd stoppen via de Android-instellingen moet je de app opnieuw openen. Zet in Android **App beheren indien ongebruikt** uit via **Meer → Diagnostiek → Android-instellingen openen**. Anders kan Android de sms-machtigingen intrekken.
- **Na een herstart** · Verwerking vóór de eerste ontgrendeling is optioneel. Actieve regels en nummers zijn dan eerder toegankelijk voor de app. Sommige toestellen stellen sms-ontvangst alsnog uit.
- **Back-ups** · Kies bij JSON-export en import regels, instellingen en logboek. Bewaar het bestand veilig. Het is onversleuteld en kan telefoonnummers en berichtinhoud bevatten.
- **Veiligheid** · Afzenders en berichten kunnen worden vervalst. Gebruik een sms-regel nooit als enige beveiliging voor toegang of kritieke systemen.

[Privacy](PRIVACY.md) · [Beveiliging](SECURITY.md) · [Bekende beperkingen](docs/limitations.md) · [Back-ups](docs/json.md) · [Wijzigingen](CHANGELOG.md) · [Zelf bouwen](docs/build.md) · [MIT-licentie](LICENSE)

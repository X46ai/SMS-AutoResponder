# Architectuur en gegevensmodel

## Componenten

De native Activity wisselt negen schermen met een gedeelde XML-container en herbruikbare kaarten. Screen bouwt de standaard Views, Rules beheert regels en simulatie, MainActivity verzorgt navigatie en instellingen. Er zijn geen externe routes die regels activeren. De enige langlevende objecten bij een geladen proces zijn de databasehelper, de klassegegevens en een executor waarvan de worker na drie seconden inactiviteit verdwijnt.

SMS_RECEIVED → SmsReceiver.parse → Dispatch.receive → Engine.check → Dispatch.attempt → Radio.send → Callback → Dispatch.callback. BootReceiver en RetryJob voeren dezelfde herstelroutine uit. Onderbreekbare verwerking werkt met korte batches van maximaal 100 actieve regels en bewaart de prioriteit en regel-ID van het laatste controlepunt. De app start standaard uitgeschakeld. Het ontbreken van sms-rechten stopt verzending.

De receiver gebruikt goAsync, een begrensde executor, een richtbudget van 2,5 seconden en finish in finally. JobScheduler krijgt alleen eenmalige taken. Een tijdelijke hersteljob na ontvangst beschermt tegen procesverlies. De eerstvolgende deadline bepaalt de volgende job. Tijdslimieten zijn coöperatief. Een reeds geblokkeerde systeemaanroep of een overvolle receiverwachtrij kan alsnog een gebeurtenis kosten. Er bestaat geen volledige garantie tussen Android-ontvangst en de eerste databasecommit.

## Tekstvergelijking

Gewone zoekmethoden vergelijken zonder trimmen, met Locale.ROOT bij hoofdletterongevoelig zoeken. Regex gebruikt een eigen Thompson-automaat met een actieve verzameling toestanden en Unicode-codepunten. Zoeken mag midden in de tekst beginnen. Gebruik ^ en $ voor de volledige tekst. Ondersteund zijn groepen, alternatieven, punt, gewone klassen en bereiken, ontkenning van een klasse, ?, * en +, alsook de escapes \d, \s, \w, \r, \n en \t. Voorbeeld: `^ALARM (ACTIEF|HERSTEL) [0-9]+$`. De punt slaat CR en LF over. De matcher gebruikt eenvoudige Unicode-hoofdletterconversie. Backreferences, lookaround, lege alternatieven en getelde herhaling ontbreken opzettelijk. Limieten zijn 512 UTF-16-eenheden, 32 niveaus, 1024 toestanden en twee miljoen bezochte toestanden per zoekactie. Een overschrijding stopt alleen die regel.

## SQLite

SQLiteOpenHelper beheert automation.db, versie 2. Schema 1 bevat de operationele tabellen. De migratie van 1 naar 2 voegt statistics toe. Een onbekende migratie breekt af zonder de database opnieuw aan te maken. De app gebruikt één proces met Store.class als synchronisatiepunt, geparameteriseerde waarden en transacties voor samengestelde wijzigingen.

| Tabel | Sleutel en inhoud |
|---|---|
| automation_settings | Enkele rij met hoofdschakelaar en gevalideerde opties |
| rules | Permanente ID, JSON-regel, titel, actief, prioriteit, aanmaak- en wijzigingstijd, laatste uitvoering en teller |
| received_events | Unieke fingerprint, ontvangsttijd, tijdelijke invoer en voortgang |
| outbox | Unieke combinatie gebeurtenis en regel, vaste tekst, nummer, SIM, status, poging en deadline |
| send_attempts | Bericht-ID, tijdstip, segmentaantal en uniek willekeurig callbacktoken |
| message_parts | Poging plus segmentnummer, afzonderlijke verzendcode en aflevering |
| rate_events | Monotone tijd, segmenten, digest van bestemming en tekst en regel-ID |
| event_log | Tijd, gebeurtenis, regelnaam, bestemming, status, reden en poging |
| statistics | Diagnostische tijdstippen en veiligheidsklok. Dashboardcijfers komen uitsluitend uit het logboek en de actuele wachtrij |

Verzendpogingen en onderdelen hebben cascadeverwijdering. Indexen ondersteunen actieve prioriteiten, deadlines, tijdvensters en logfilters. De vingerafdruk gebruikt SHA-256 met lengtevelden over afzender, abonnement, netwerkdatum, ruwe PDU’s en samengevoegde tekst. Afgehandelde fingerprints verlopen na twee minuten bij onderhoud. Twee technisch identieke berichten zijn soms niet te onderscheiden. De echo-controle vergelijkt afzender en tekst met recent uitgaande bestemming en tekst gedurende tien minuten.

Tijdvensters, cooldown en jobdeadlines volgen elapsedRealtime met een persistente offset. Na een herstart telt de laatste vastgelegde veiligheidsklok plus de nieuwe uptime. Onzekere tijd tijdens uitschakeling levert geen extra verzendbudget op. Dit kan wachttijden verlengen. Weergavetijden en bewaartermijnen gebruiken de kalenderklok.

Bij het kiezen van Direct Boot koppelt SQLite een afzonderlijke database private-history.db in gebruikersopslag via ATTACH. Een transactie verplaatst bestaande logregels, inactieve regelinhoud en de inhoud van afgesloten acties naar de tabellen history, inactive en completed. VACUUM bouwt het operationele bestand opnieuw op voordat het wordt verplaatst. De operationele regels behouden stabiele ID’s. Alleen actieve regelteksten blijven nodig voor de matcher. Bij het terugschakelen blijven beide bestanden in gebruikersopslag. Tijdelijke views voegen na ontgrendeling de inhoud samen voor beheer, export en bevestigde handmatige verzending. Afgesloten acties en tijdelijke logcodes die tijdens een vergrendelde boot ontstaan, worden bij de eerstvolgende opening na ontgrendeling overgebracht.

De standaardinstellingen voor de interface en de Direct Boot-keuze gebruiken SharedPreferences. De wissel van opslagcontext houdt de gedeelde Store.class-vergrendeling vast. Nieuwe acties en callbacks wachten tot de database opnieuw geopend is. Zowel de ingeschakelde toestand als de bestaande wachtrij blijven bewaard. moveDatabaseFrom verplaatst de database. Bij twee concurrerende kopieën stopt de app uit veiligheidsoverwegingen. Het optionele transcript heeft een eigen credential-protected SQLite-bestand met tijd, afzender en tekst. Het wordt nooit meegenomen in de apparaatbeveiligde database.

## Verzendstatusmachine

1. QUEUED ontstaat in dezelfde transactie als de voortgang van de regelverwerking. Een geblokkeerde regel eindigt in BLOCKED. Een geannuleerde actie eindigt in CANCELLED.
2. De app controleert rechten, activiteit, SIM, limieten en segmentering. De reservering, poging, segmenten en REQUESTED worden vastgelegd vóór de externe aanroep. Het dashboard telt een regeluitvoering bij de eerste aanvraag.
3. Elke verzendcallback verandert alleen een nog openstaand segment van de actuele poging. Volledig bevestigd wordt SENT. Na tien minuten zonder volledige bevestiging wordt de actie UNCERTAIN. Hetzelfde geldt voor deels succesvolle verzending en een onzekere overdracht.
4. Uitsluitend expliciete NO_SERVICE of RADIO_OFF op alle segmenten kan RETRY geven. De standaardintervallen zijn opeenvolgende vertragingen. Een definitieve fout of uitgeput aantal pogingen geeft FAILED. Handmatige herhaling vanuit FAILED of UNCERTAIN vereist bevestiging, de actieve regel en opnieuw veiligheidscontrole.
5. Positieve status-PDU’s voor alle segmenten geven DELIVERED. Afwijzing van aflevering of ontbrekende bevestiging na circa 24 uur geeft UNKNOWN met zo mogelijk een reden. Een ontbrekend rapport veroorzaakt geen nieuwe sms. Oude pogingen worden genegeerd. Late callbacks kunnen een onzekere uitkomst verduidelijken zolang de poging bestaat.

De SQLite-transactie kan de radio-overdracht niet atomair omvatten. Een crash tussen reservering en overdracht kan daarom tot een onzekere status leiden. Dit is een bewuste keuze om kosten door ongecontroleerde herhaling te voorkomen.

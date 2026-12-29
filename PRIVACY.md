# Privacyverklaring

SMS AutoResponder leest uitsluitend nieuwe sms-gebeurtenissen die Android doorgeeft. Het programma leest geen inbox, contacten of locatie. Er is geen internetmachtiging, tracking, advertentiecode, telemetrie of externe gegevensverwerking door de app. De mobiele provider verwerkt uitgaande sms-berichten en kan kosten rekenen. Android kan verzonden berichten ook in de systeemdatabase registreren.

Regels, nummers en teksten blijven in interne appopslag. Voor crashherstel bewaart de app tijdelijk afzender en tekst totdat de regelverwerking is afgerond of geannuleerd. Een SHA-256-fingerprint ondersteunt korte deduplicatie. Een hash is geen versleuteling. De app stuurt uitsluitend de tekst die de gebruiker heeft ingesteld.

Het standaardlog bevat tijd, regelnaam, bestemming, status, foutcode en poging. Volledige inhoudslogging staat standaard uit. Ingeschakeld bewaart zij overeenkomende teksten en afzenders afzonderlijk, uitsluitend na ontgrendeling. De standaardretentie is 30 dagen en maximaal 10.000 regels per log. Onderhoud vindt plaats bij activiteit. Niet-afgehandelde acties blijven staan voor herstel. Logboek wissen verwijdert beide logs, zonder veiligheidslimieten of tellers te resetten. Gebruik Alle appgegevens wissen voor een complete lokale reset.

Direct Boot staat uit. Activering verplaatst operationele gegevens zoals actieve regels, bijbehorende nummers, vaste teksten, wachtende acties en veiligheidstellers naar apparaatbeveiligde opslag. Daardoor zijn deze gegevens vóór de eerste ontgrendeling voor de app beschikbaar. Inactieve regelteksten, afgesloten berichtgegevens en de bestaande logboeken blijven achter de gebruikersontgrendeling. Tijdens de vergrendelde boot kunnen nieuwe operationele gegevens tijdelijk in apparaatopslag staan. De app verplaatst historie bij de eerste verwerking na ontgrendeling. Automatische Android-back-up en gegevensoverdracht zijn uitgesloten in de appconfiguratie.

Een zelfgemaakte JSON-export kan gevoelige gegevens bevatten. Bewaar exports lokaal en verwijder ze afzonderlijk. De app heeft geen pincode. Gebruik de normale toestelvergrendeling.

# Beveiliging

Meld een kwetsbaarheid bij voorkeur via een privébeveiligingsmelding aan de repositorybeheerder. Deel uitsluitend synthetische voorbeelden, Android-versie, appversie en stappen om het probleem te reproduceren. Deel geen echte berichten, sleutels of exports in een openbaar issue.

Sms biedt geen afzenderauthenticatie. Ook filters, cooldown en lusdetectie zijn geen autorisatie. Beperk regels tot concrete zoekteksten, controleer ieder nummer en kies lage limieten. Korte of verdachte bestemmingen vereisen een afzonderlijke waarschuwing. De lokale herkenning kent geen volledige tarieflijst.

De sms-receiver vereist de Android-systeemmachtiging BROADCAST_SMS. Boot- en callbackreceivers zijn privé. De jobservice vereist BIND_JOB_SERVICE. Alleen het dashboard is publiek te openen en verwerkt geen externe navigatie- of verzendopdrachten. Expliciete callback-intents gebruiken een willekeurig token, segmentnummer en actietype. De verzendcallback is onveranderbaar. Alleen het gerichte afleverrapport laat invulling van de status-PDU toe. De database accepteert alleen bekende actuele pogingen en segmenten.

Gebruik ondertekende builds en bewaar signingmateriaal buiten het project. Stop automatisering bij onverwacht gedrag. Controleer ook reeds aan de provider overgedragen berichten. Fysieke toegang tot een ontgrendeld toestel geeft toegang tot de instellingen.

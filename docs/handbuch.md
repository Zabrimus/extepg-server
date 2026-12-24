# Benutzerhandbuch

*English version: [manual_en.md](manual_en.md)*

Dieses Handbuch beschreibt die Web-Oberfläche des extepg-servers. Installation und Konfiguration stehen in der
[README](../README_de.md), die REST-Schnittstelle in [rest-api.md](rest-api.md).

## Überblick

Der Server sammelt EPG aus mehreren Quellen, führt es zusammen und gibt es an die VDRs weiter:

1. **EPG der VDRs:** Das Plugin `vdr-plugin-extepg` meldet das EPG, das der VDR selbst empfängt.
2. **Externe Quellen:** XMLTV-Dateien externer Grabber und die beiden internen Grabber.
3. **Zusammenführen:** Etwa alle zehn Minuten führt der Server die Quellen je VDR-Kanal zusammen, und zwar
   nur für Kanäle, deren EPG oder Zuordnung sich seitdem geändert hat. Welche Quelle zu
   welchem Kanal gehört, legt die [Kanalzuordnung](#kanalzuordnung) fest. Eine XMLTV-Sendung gehört zu einer
   VDR-Sendung, wenn der Titel ähnlich ist und Start und Ende höchstens 15 Minuten abweichen, oder bei anderem Titel
   (z.B. Originaltitel) Start und Ende höchstens 3 Minuten abweichen. Eine XMLTV-Sendung ohne Gegenstück, deren Zeit
   zu mehr als der Hälfte von VDR-Sendungen belegt ist, wird verworfen: Dort gilt das Programm des Senders. Sonst
   wird sie auf die Lücke im VDR-EPG gekürzt (z.B. ein Film, den ein Regionalfenster unterbricht); bleiben weniger als
   5 Minuten, entfällt sie.
   Staffel und Folge werden mit den Episodenlisten von eplists.de ergänzt, wenn Titel und Kurztext exakt
   übereinstimmen, auch bei Sendungen, für die es nur das EPG des VDR gibt. Hängt der Sender an den Kurztext noch
   eigene Angaben an, genügt es, wenn der Kurztext aus der Episodenliste am Anfang steht und danach eine solche Angabe
   folgt: Genre mit Land und Jahr („Der rote Handschuh Mystery, USA 2005 Altersfreigabe: ab 12“), ein Sternchen
   („Opfer * Krimiserie, D 2021“), die Folgennummer in Klammern („Der Abschied (10) * Comedyserie“, die Zahl muss
   zur Folge passen), „...“, „(WH vom …“ oder „Altersfreigabe“. Der Kurztext wird dann durch den aus der
   Episodenliste ersetzt. Folgt dagegen etwas wie „- Teil 2“ oder „kehrt zurück“, gehört es zum Titel der Folge, und
   der kürzere Eintrag der Episodenliste wird nicht genommen. Anführungszeichen zählen beim Vergleich nicht:
   „Der Fall `Dax'“ im EPG passt zu „Der Fall 'Dax'“ in der Episodenliste, ebenso „Der Fall Dax“. Hängt der Sender
   den Folgentitel an den Titel an („Unsere Schule ist die Beste - Der blinde Passagier“), werden Titel und Kurztext
   getrennt, wenn der Teil vor „ - “ eine Serie der Episodenlisten ist und der Teil danach eine ihrer Folgen; der
   Kurztext des Senders entfällt dann. Steht der ganze Titel als Serie in den Episodenlisten, bleibt er unverändert.
4. **Suchtimer:** Direkt danach laufen die [Suchtimer](#suchtimer) und legen für passende Sendungen Timer an. Hat sich
   seit dem letzten Lauf weder das EPG noch ein Suchtimer oder Timer geändert, fällt der Lauf aus, spätestens nach einer
   Stunde laufen sie aber wieder.
5. **VDR:** Die VDRs holen sich das zusammengeführte EPG und die Timer-Änderungen ab.

Timer werden etwa alle 20 Sekunden mit den VDRs abgeglichen. Änderungen in der Oberfläche kommen also nicht sofort,
aber zeitnah im VDR an.

## Bedienung allgemein

Die Oberfläche ist unter `http://<server>:8080/` erreichbar. Links ist das Menü (über ☰ ein- und ausklappbar), oben die
Knöpfe der jeweiligen Seite. Neben dem Titel *ExtEPG* steht die Version des Servers.

- **Sprache:** Deutsch oder Englisch. Zu Beginn gilt die Sprache des Browsers, oben rechts lässt sie sich umschalten.
  Die Wahl wird im Browser gespeichert.
- **Suchfelder** (mit Lupe) gibt es in allen Übersichten. Sie durchsuchen alle Spalten, Groß- und Kleinschreibung
  spielt keine Rolle. Bei mehreren Wörtern muss jedes irgendwo vorkommen: `tatort ard` findet Tatort-Timer auf
  ARD-Kanälen.
- **VDR-Auswahl:** In den Übersichten für Timer und Suchtimer zeigt die Auswahl „Alle VDRs“ neben dem Suchfeld auf
  Wunsch nur die Einträge eines VDR. Sie wirkt zusammen mit dem Suchfeld, das ✕ hebt sie wieder auf.
- **Sortieren:** Ein Klick auf einen Spaltenkopf mit Pfeilen sortiert nach dieser Spalte.
- **Aktualisierung:** Die Übersichten für Timer und Suchtimer aktualisieren sich selbst, wenn sich etwas ändert, auch
  durch einen VDR oder einen Suchtimer-Lauf. Bei Kanalzuordnung, Timer-Duplikaten und VDRs gibt es dafür einen
  Knopf *Aktualisieren*.

## Programm

Die Programmübersicht zeigt die Kanäle als Zeilen und die Sendungen auf einer Zeitachse. Ein Klick auf eine Sendung
öffnet ihre Details. Oben im Detaildialog lassen sich direkt Aufnahmen und Umschalttimer anlegen:

- **VDR:** Zur Auswahl stehen nur VDRs, deren Plugin mit Timer-Synchronisation (`-t`) oder mit Umschalttimern (`-s`)
  läuft. Vorausgewählt ist der VDR der Übersicht, sonst der erste. Die Knöpfe sind nur aktiv, wenn der gewählte VDR
  die jeweilige Funktion unterstützt.
- **Timer anlegen** öffnet den [Timerdialog](#timer-anlegen-und-bearbeiten) mit Kanal, Verzeichnis (Titel), Datum und
  Uhrzeiten der Sendung. Vor- und Nachlauf des VDR sind schon eingerechnet.
- **Suchtimer anlegen** gibt es nur bei Serien, also bei Sendungen mit Staffel oder Folge oder mit Titeln, die im EPG
  mit verschiedenen Kurztexten vorkommen. Der [Suchtimerdialog](#suchtimer-bearbeiten) ist vorbelegt mit dem Titel
  (exakt), dem Kanal der Sendung und der Duplikatprüfung auf Titel und Staffel/Episode, wenn diese bekannt sind, sonst
  auf Titel und Kurztext.

- **Umschalten** legt sofort einen [Umschalttimer](#umschalttimer) an: Der VDR fragt 60 Sekunden vor Beginn im OSD,
  ob er auf die Sendung umschalten soll. Bei einer laufenden Sendung schaltet er sofort um, ohne zu fragen. Gibt es
  schon einen, heißt der Knopf *Umschalten löschen*. Für Sendungen, die schon zu Ende sind, ist er gesperrt.

Timer- und Suchtimerdialog speichern erst mit *Speichern*; danach zeigt die Übersicht den neuen Timer. Sendungen mit
wartendem Umschalttimer tragen ein blaues ⇄.

## Timer

Die Seite zeigt die Timer aller VDRs.

### Spalten

| Spalte | Inhalt |
|---|---|
| Kanal | Name des Kanals. Hat kein VDR den Kanal gemeldet (z. B. veraltete Kanalliste), steht hier die Kanal-ID |
| ⚙ | Stand des Abgleichs mit dem VDR, siehe unten |
| Whd. | Bei Serientimern die Wochentage als Buchstaben (`MDMDFSS`, `-` = nicht gesetzt) |
| Zeit | Datum und Uhrzeit von–bis, in der Zeitzone des VDR |
| Event | Titel (ohne EPG der Dateiname), darunter Kurztext und – bei Timern eines Suchtimers – 🔍 mit dessen Namen |
| Folge | Staffel und Folge, z.B. `S02E05` |
| VDR | Name des VDR, darunter der Dateiname der Aufnahme |

Rechts in jeder Zeile: ✎ öffnet den Timer zum Bearbeiten, 🗑 löscht ihn.

Ein Klick auf eine Zeile zeigt das EPG der Sendung. Ein Klick auf den Suchtimer-Namen (🔍) öffnet den Suchtimer.

### Abgleich mit dem VDR

Die Spalte ⚙ und die Schrift zeigen, ob der VDR den aktuellen Stand schon hat:

| Anzeige | Bedeutung |
|---|---|
| kein Symbol | Timer ist im VDR so vorhanden |
| ＋ | neu, wird im VDR angelegt |
| ± | geändert, wird im VDR geändert |
| − | gelöscht, wird im VDR gelöscht |
| normale Schrift | Timer aktiv, abgeglichen |
| fett, violett | Timer aktiv, Änderung noch nicht im VDR |
| kursiv, rot | Timer inaktiv, abgeglichen |
| kursiv, violett | Timer inaktiv, Änderung noch nicht im VDR |

### Dubletten

Ein Symbol ⧉ vor dem Titel markiert eine **Dublette**: einen Timer ohne Suchtimer, dessen Sendung ein Suchtimer bereits
an anderer Stelle aufnimmt oder aufgenommen hat. Der Tooltip nennt Suchtimer, Zeit und Kanal. Solche Timer sind meist
überflüssig. Mit *Nur Dubletten* in der Kopfleiste zeigt die Liste nur diese Timer.

### Sendung verschoben

Ein rotes Warndreieck vor dem Titel zeigt, dass Timer und Sendung nicht zusammenpassen: Die Sendung liegt nicht ganz
im Timer, oder ihr Titel ist nicht der, für den der Timer angelegt wurde (bei Timern ohne Suchtimer: steht nicht im
Dateinamen). Das passiert, wenn eine Sendung weit verschoben wird: Der VDR ordnet dem Timer dann die Sendung zu, die
seine Zeit überdeckt, und die Liste zeigt diese. Der Tooltip nennt den Grund. Solche Timer sollten von Hand geprüft
werden; mit *Sendung verschoben* in der Kopfleiste zeigt die Liste nur diese Timer.

Timer eines Suchtimers führt ExtEPG selbst nach, auch bei weit verschobenen Sendungen: maßgeblich ist der Titel der
Sendung, für die der Suchtimer den Timer angelegt hat. Gehört die Event-ID inzwischen zu einer anderen Sendung, wird
der Timer auf die Sendung desselben Titels gelegt, deren Beginn ihm am nächsten liegt (höchstens 12 Stunden entfernt);
gibt es keine, bleibt er unverändert.

### Timer, die nicht mehr zum Suchtimer passen

Wird ein Suchtimer geändert, bleiben seine bereits angelegten Timer erhalten, auch wenn ihre Sendung die neuen Kriterien
nicht mehr erfüllt. *Passt nicht mehr* in der Kopfleiste zeigt nur solche Timer: Timer eines Suchtimers, deren Sendung
kein Treffer seiner Suche mehr ist oder deren Suchtimer inzwischen zu einem anderen VDR gehört. Berücksichtigt werden
künftige Einzeltimer, zu denen eine Sendung im EPG gefunden wird. Hat ein Suchtimer einen ungültigen Suchausdruck,
werden seine Timer nicht geprüft. Mit der Kopfzeilen-Checkbox lassen sich die gefundenen Timer markieren und dann
gesammelt löschen.

### Mehrere Timer bearbeiten

Über die Kästchen links lassen sich Timer auswählen. *löschen*, *aktivieren* und *deaktivieren* in der Kopfleiste
wirken auf alle ausgewählten. *Auswahl umkehren* wählt die sichtbaren, nicht ausgewählten Timer aus und hebt die
Auswahl der übrigen auf. Ändert sich der Filter, wird die Auswahl aufgehoben, damit keine ausgeblendeten Timer
mitbearbeitet werden.

*Nur inaktive* in der Kopfleiste zeigt nur Timer, die im VDR inaktiv sind, z.B. um sie gesammelt wieder zu
aktivieren.

Neben Suchfeld und VDR-Auswahl gibt es eine Suchtimer-Auswahl („Alle Suchtimer“): Sie zeigt nur die Timer eines
Suchtimers, mit *(ohne Suchtimer)* nur die Timer, die zu keinem Suchtimer gehören.

### Timer anlegen und bearbeiten

*Neuer Timer* öffnet einen leeren Dialog, ✎ den Dialog für einen vorhandenen Timer.

| Feld | Bedeutung |
|---|---|
| Aktiv | Timer im VDR aktiv oder inaktiv |
| Kanal | Kanal der Aufnahme. Bei vorhandenen Timern nicht änderbar |
| Titel, Kurztext | Nur zur Anzeige, bei vorhandenen Timern |
| Server | VDR, auf dem aufgenommen wird |
| Verzeichnis | Dateiname der Aufnahme; `~` trennt Verzeichnisse, z.B. `Serien~Tatort` |
| Wochentag | Für Serientimer die Wochentage. Leer = einmalige Aufnahme |
| Datum | Tag der Aufnahme, bei Serientimern der erste Tag |
| Anfang, Ende | Uhrzeit im Format `HH:MM`. Liegt das Ende vor dem Anfang, endet die Aufnahme am Folgetag |
| VPS | Aufnahme über VPS steuern |
| Priorität, Lebensdauer | Werte für den VDR, 0–99 |

Ein einmaliger Timer, der schon vorbei ist, wird nicht gespeichert.

Ändert man die Zeiten eines Timers, den ein Suchtimer angelegt hat, bleiben diese Zeiten fest. Sonst verschiebt der
Server die Zeiten solcher Timer mit, wenn sich die Sendung im EPG verschiebt.

## Suchtimer

Suchtimer durchsuchen das zusammengeführte EPG und legen für jede passende Sendung einen Timer auf ihrem VDR an. Sie
laufen nach jedem Zusammenführen, also etwa alle drei Minuten.

### Übersicht

| Spalte | Inhalt |
|---|---|
| Aktiv | Suchtimer ein- oder ausschalten, direkt per Klick |
| Timer aktiv | Ob neue Timer im VDR aktiv oder inaktiv angelegt werden, direkt per Klick umschaltbar. Bereits angelegte Timer behalten ihren Zustand |
| Name | Name des Suchtimers |
| Suchkriterien | Kurzfassung aller gesetzten Kriterien, vollständig im Tooltip |
| Treffer | Passende Sendungen beim letzten Lauf oder Speichern; `-1` bei einem ungültigen Suchausdruck |
| VDR | VDR, auf dem die Timer angelegt werden |

Rechts: ✎ bearbeiten, ▶ [Testlauf](#testlauf), 🗑 löschen. Beim Löschen eines Suchtimers bleiben die bereits
angelegten Timer erhalten.

### Suchtimer bearbeiten

Oben stehen die allgemeinen Einstellungen, darunter aufklappbare Bereiche für die Kriterien. Ein zugeklappter Bereich
zeigt in einer Zeile, was eingestellt ist, oder *– keine Einschränkung –*. Bereiche mit Einstellungen sind beim Öffnen
aufgeklappt.

**Allgemein**

| Feld | Bedeutung |
|---|---|
| Name | Eindeutiger Name |
| VDR | VDR, auf dem die Timer angelegt werden. Gesucht wird nur auf Kanälen, die dieser VDR kennt |
| Suchtimer aktiv | Abgeschaltet legt der Suchtimer keine neuen Timer an. Bereits angelegte Timer bleiben und werden weiter an verschobene Sendungen angepasst |
| Timer aktiv | Ob die angelegten Timer im VDR aktiv oder inaktiv sind. Nicht zu verwechseln mit *Suchtimer aktiv* |
| VPS | Angelegte Timer nutzen VPS |
| Nur VDR EPG | Nur Sendungen finden, die der VDR selbst im EPG hat, keine reinen XMLTV-Sendungen |
| Priorität, Lebensdauer | Werte für die angelegten Timer, 0–99 |

Alle Kriterien müssen gleichzeitig zutreffen. Ein leeres Kriterium schränkt nicht ein.

**Titel, Kurztext, Beschreibung**

Je Feld ein Suchbegriff (*Suche nach…*) und ein Ausschlussbegriff (*Aber nicht nach…*), jeweils mit Suchart:

| Suchart | Trifft zu, wenn das Feld … |
|---|---|
| Exakt | genau dem Begriff entspricht |
| Beinhaltet | den Begriff enthält |
| Regexp | auf den regulären Ausdruck passt (PostgreSQL-Syntax). Ein ungültiger Ausdruck wird beim Speichern gemeldet |

*Groß-/Kleinschreibung beachten* unterscheidet zwischen `Tatort` und `tatort`.

Beispiel: Titel *beinhaltet* `Tatort`, Kurztext *aber nicht* `Wiederholung`.

**Kanäle, Kanalgruppen**

*Nur für diese …* beschränkt die Suche auf die gewählten Kanäle bzw. Gruppen, *Aber nicht für diese …* schließt Kanäle
bzw. Gruppen aus.

**Kategorien**

| Einstellung | Wirkung |
|---|---|
| Nur diese Kategorien suchen | Die Sendung hat mindestens eine der gewählten Kategorien |
| + Exakt nur diese Kategorien suchen | Die Sendung hat nur Kategorien aus der Auswahl (und mindestens eine) |
| Aber nicht diese Kategorien | Die Sendung hat keine der gewählten Kategorien |
| + Exakt nur diese Kategorien ausschließen | Ausgeschlossen werden nur Sendungen, deren Kategorien alle in der Auswahl liegen |

**Staffel/Episode/FSK**

- *Staffel* und *Episode* nehmen eine Zahl oder einen Bereich: `3`, `1-3`, `3-` (ab 3), `-3` (bis 3). Sendungen ohne
  diese Angabe werden dann nicht gefunden.
- *FSK ab* findet nur Sendungen mit mindestens dieser Altersfreigabe; Sendungen ohne Freigabe werden dann nicht
  gefunden.
- *Nur Sendungen ohne Staffel/Folge* findet nur Sendungen, die zu keiner Serie gehören: weder Staffel noch Folge sind
  bekannt. Staffel und Episode sind dann gesperrt. Daily Soaps mit Folgennummer, aber ohne Staffel, fallen ebenfalls
  heraus.

**Tage/Zeit**

- *Start von/bis* begrenzt den Beginn der Sendung, *Stop von/bis* ihr Ende, jeweils in der Zeitzone des VDR. Liegt der
  Anfang eines Fensters nach seinem Ende, z.B. 23:00 bis 01:00, reicht es über Mitternacht.
- *Tage* beschränkt auf Wochentage. Keine Auswahl bedeutet alle Tage.

**Duplikate**

Mit *Duplikate prüfen* legt der Suchtimer keinen Timer für eine Sendung an, die schon einmal aufgenommen oder geplant
wurde. Verglichen werden die angekreuzten Felder (Titel, Kurztext, Staffel, Episode) mit allen Einträgen der
[Timer-Duplikate](#timer-duplikate) – über alle Suchtimer hinweg. Fehlt bei einer Sendung ein angekreuztes Feld (z.B.
kein Kurztext), passt es nur zu Einträgen, bei denen es ebenfalls fehlt. Mindestens eines der angekreuzten Felder muss
einen Wert haben, sonst wird nicht auf Duplikate geprüft.

Typisch für Serien: *Titel* und *Kurztext*, oder *Titel*, *Staffel* und *Episode*.

Unabhängig davon legt ein Suchtimer für dieselbe Sendung nie zweimal einen Timer an.

**Knöpfe**

*Testen* startet einen [Testlauf](#testlauf) mit den Werten im Dialog, ohne zu speichern. *Speichern* übernimmt den
Suchtimer; er läuft beim nächsten Durchgang. Sind Eingaben fehlerhaft, wird der betroffene Bereich aufgeklappt und das
Feld markiert.

### Was beim Lauf passiert

Für jede gefundene Sendung prüft der Suchtimer der Reihe nach:

1. Liegt der Kanal auf seinem VDR? Wenn nicht, wird die Sendung übersprungen.
2. Ist sie laut Duplikatprüfung schon aufgenommen oder geplant? Dann wird sie übersprungen.
3. Gibt es dafür schon einen Timer ohne Suchtimer, z.B. im VDR von Hand angelegt? Dann übernimmt der Suchtimer
   diesen Timer, statt einen zweiten anzulegen. Dessen Zeiten bleiben unverändert.
4. Sonst legt er einen neuen Timer an. Start und Ende enthalten den Vor- und Nachlauf des VDR, bei VPS die VPS-Zeit.
   Der Dateiname ist `Titel~01x05 - Kurztext` (anpassbar, siehe README).

Jede angelegte oder übernommene Sendung wird in die [Timer-Duplikate](#timer-duplikate) eingetragen.

Verschiebt sich eine Sendung später im EPG, passt der Server die Zeiten des Timers an, solange sie nicht von Hand
geändert wurden.

### Testlauf

▶ in der Übersicht oder *Testen* im Dialog zeigt alle Sendungen, die der Suchtimer jetzt finden würde, mit Kanal,
Zeit, Titel, Kurztext, Folge, FSK und Kategorie. Die Duplikatprüfung wird dabei nicht angewendet; es werden keine
Timer angelegt.

- Ein Klick auf eine Zeile zeigt die Beschreibung.
- *Timer anlegen* öffnet den Timer-Dialog mit den Werten dieser Sendung, z.B. um eine einzelne Folge von Hand
  aufzunehmen.

## Kanalzuordnung

Die Seite legt fest, welche externen EPG-Kanäle zu welchem VDR-Kanal gehören. Ohne Zuordnung erhält ein Kanal nur das
EPG, das der VDR selbst empfängt.

### Übersicht

Je VDR-Kanal: Nummer, Kanalgruppe, Name, Kanal-ID und rechts die Zuordnungen in der Form
`1. Anzeigename, Quelle (Ext-ID)`. ✎ öffnet den Dialog.

### Zuordnung bearbeiten

Oben stehen die aktuellen Zuordnungen, darunter alle Kanäle der externen Quellen mit Logo, Name, Quelle und Ext-ID.

- ＋ in der Liste fügt einen Kanal hinzu, − entfernt eine Zuordnung.
- Das Filterfeld über der Liste sucht in Name, Quelle und Ext-ID.
- Die Nummer vor jeder Zuordnung ist die **Reihenfolge**. Die Nummern müssen eindeutig sein, und die `1` muss vergeben
  sein (oder es gibt gar keine Zuordnung).
- Zuordnungen mit dem Zusatz *[derzeit nicht geliefert]* stammen von Kanälen, die ihre Quelle im Moment nicht liefert.

Die Reihenfolge wirkt so:

- **Quelle 1** liefert das Programmraster. Ihre Sendungen werden mit denen des VDR zusammengeführt, wenn Zeit und Titel
  passen. Kurztext und Beschreibung kommen dann bevorzugt aus dieser Quelle, Titel, Event-ID und VPS vom VDR. Sendungen,
  die nur der VDR oder nur Quelle 1 kennt, werden ebenfalls übernommen.
- **Weitere Quellen** (2, 3, …) ergänzen nur: ihre passenden Sendungen liefern zusätzliche Beschreibungen und Details
  wie Darsteller und Bewertungen.

Die Änderung gilt sofort, beim nächsten Zusammenführen bekommt der Kanal das neue EPG. Die Zuordnung lässt sich als
`channelmap.conf` [exportieren](#export); zum Verhältnis von Datei und Oberfläche siehe die README.

## Umschalttimer

Für Sendungen, die man sehen, aber nicht aufnehmen will. Angelegt werden sie im Detaildialog der
[Programmübersicht](#programm) mit *Umschalten*. Voraussetzung ist das Plugin ab Version 0.8 mit der Option `-s`.

60 Sekunden vor Beginn zeigt der VDR im OSD z.B. „Tatort um 20:15 auf Das Erste HD - OK schaltet um“. Mit *OK*
schaltet er um, ohne Tastendruck bleibt er auf dem Kanal. Läuft gerade eine Wiedergabe, erscheint nur ein Hinweis.
Steht der VDR schon auf dem Kanal, fragt er nicht. Verschiebt sich die Sendung im EPG, fragt er zur neuen Zeit.
Wird der Umschalttimer für eine Sendung angelegt, die schon läuft, schaltet der VDR sofort um, ohne zu fragen (bei
einer Wiedergabe erscheint nur ein Hinweis). Wurde er vor Beginn angelegt und der VDR erst während der Sendung
eingeschaltet, fragt er dagegen („Tatort läuft auf Das Erste HD - OK schaltet um“).

Die Übersicht zeigt alle Umschalttimer mit ihrem Ergebnis:

| Status | Bedeutung |
|---|---|
| wartet | Der VDR fragt 60 Sekunden vor Beginn |
| umgeschaltet | Mit *OK* bestätigt, oder der Kanal lief schon |
| nicht umgeschaltet | Nicht bestätigt, oder es lief eine Wiedergabe |
| nicht möglich | Der Kanal fehlt auf dem VDR, oder das Umschalten ist fehlgeschlagen (z.B. kein Tuner frei) |
| verpasst | Die Sendung ist zu Ende, ohne dass der VDR sich gemeldet hat (ausgeschaltet oder Plugin ohne `-s`) |

*Ausgewählte löschen* entfernt Umschalttimer; eine Woche nach dem Ende der Sendung löscht der Server sie selbst.

## Timer-Duplikate

Die Liste enthält alle Sendungen, für die ein Suchtimer einen Timer angelegt oder übernommen hat. Sie ist das
Gedächtnis der [Duplikatprüfung](#suchtimer-bearbeiten): Was hier steht, nimmt kein Suchtimer mit passender
Duplikatprüfung noch einmal auf, auch wenn die Aufnahme längst gelöscht ist.

Spalten: VDR, Kanal, Start, Ende, Titel, Untertitel und Folge (`S01E05`, `??` = unbekannt).

Einträge werden nicht automatisch gelöscht. Löschen ist sinnvoll, wenn eine Sendung erneut aufgenommen werden soll,
z.B. weil die Aufnahme misslungen ist: Einträge auswählen, *Ausgewählte löschen*. Beim nächsten Lauf legt der
Suchtimer wieder einen Timer an, sofern die Sendung noch einmal im EPG steht.

## VDRs

Alle VDRs, die sich schon einmal beim Server angemeldet haben.

| Spalte | Bedeutung |
|---|---|
| VDR | Name des VDR (`SVDRPHostName`) |
| Status | *online*, wenn sich der VDR in den letzten 20 Minuten gemeldet hat, sonst *offline* |
| Zuletzt gemeldet | letzte Anmeldung, in der Zeitzone des VDR. Der Server schreibt sie nur alle 5 Minuten fort |
| Plugin-Version | Version von `vdr-plugin-extepg`. *unbekannt (älteres Plugin)*: das Plugin schickt seine Version noch nicht mit |
| MAC-Adresse | Netzwerkkarte des VDR, über die er den Server erreicht (oder mit `--mac` im Plugin festgelegt); Grundlage für Wake-on-LAN. *-*: noch keine gemeldet, z. B. bei älteren Plugins |
| Wake-on-LAN | *ausgeschaltet*: `wol` nicht aktiviert. *keine MAC*: kann nicht geweckt werden. *bereit*: wird beim nächsten neuen Timer geweckt. *geweckt* bzw. *fehlgeschlagen* mit Zeit und Anzahl der neuen Timer bzw. *manuell*: letzter Weckversuch; bei einem Fehler zeigt der Tooltip die Meldung, der Versuch wird beim nächsten Timer-Ereignis wiederholt. Dahinter *Karte: WOL aus* bzw. *Karte: kein WOL*, wenn das Plugin (ab 0.7) Wake-on-LAN an der Netzwerkkarte als ausgeschaltet bzw. nicht unterstützt meldet; geweckt wird trotzdem, falls WOL erst beim Herunterfahren eingeschaltet wird |
| Aktion | *Wecken* schickt sofort ein Magic Packet, unabhängig von neuen Timern und auch wenn `wol` nicht aktiviert ist. Nur mit bekannter MAC-Adresse. Der Papierkorb entfernt den VDR, siehe unten |
| Adresse | Host und Port des HTTP-Servers im Plugin, über die der Server den VDR erreicht |
| Zeitzone | Zeitzone des VDR |
| Vorlauf / Nachlauf | Vor- und Nachlaufzeit für Aufnahmen in Minuten, wie im VDR eingestellt |

Mit `wol=enabled` in `/etc/extepg/extepg.properties` weckt der Server einen VDR per Wake-on-LAN, sobald für ihn ein
neuer Timer angelegt wurde, in der Oberfläche oder von einem Suchtimer. Voraussetzung ist eine MAC-Adresse in dieser
Liste. Geweckt wird nur einmal je neuem Timer, auch über einen Neustart des Servers hinweg; läuft der VDR schon,
stört das Paket nicht. Details in der README.

**VDR entfernen:** Der Papierkorb in der Spalte *Aktion* löscht einen VDR, der nicht mehr gebraucht wird, nach
einer Rückfrage. Mit ihm verschwinden seine Timer, seine Einträge in den Timer-Duplikaten und seine Kanalliste auf
dem Server; im VDR selbst ändert sich nichts. Legen Suchtimer Timer für diesen VDR an, geht das nicht: Die Rückfrage
nennt dann die Suchtimer, in denen zuerst ein anderer VDR gewählt werden muss. Läuft das Plugin auf dem VDR weiter,
meldet er sich innerhalb weniger Minuten neu an und überträgt seine Timer erneut; zum dauerhaften Entfernen also
zuerst das Plugin abschalten.

## Datenquellen

Die beiden internen Grabber und der Import der Episodenlisten von eplists.de. Was hier eingestellt wird, speichert der
Server in der Datenbank; es hat Vorrang vor `/etc/extepg/extepg.properties` und gilt sofort, ohne Neustart.
**Auf Datei zurücksetzen** löscht die gespeicherten Werte eines Abschnitts, danach gelten wieder die aus der Datei. Die
Rückfrage nennt diese Werte; schaltet das Zurücksetzen einen Grabber aus, wird wie beim Ausschalten aufgeräumt. Der
Knopf ist nur aktiv, wenn für den Abschnitt etwas gespeichert ist.

**Interne Grabber**

- **Aktiv** schaltet den Grabber ein oder aus. Beim Ausschalten werden nach einer Rückfrage seine Kanäle und sein EPG
  gelöscht, ein laufender Abruf bricht ab. Die Kanalzuordnungen bleiben erhalten. Nach dem erneuten Einschalten holt
  der Grabber die Daten beim nächsten Durchlauf, spätestens nach 10 Minuten.
- **Wartezeit (Stunden)** zwischen zwei Abrufen, 6 bis 720. Der Server prüft alle 10 Minuten, ob ein Abruf fällig ist.
- **Jetzt starten** ruft die Daten sofort ab, ohne die Wartezeit abzuwarten. Die Grabber laufen nacheinander: Läuft
  gerade der andere, steht der Status auf *wartet auf den Start*.

**Episodenlisten (eplists.de)**

- **Prüfintervall (Tage)**, 3 bis 365: so oft fragt der Server bei eplists.de nach einer neuen Version. Nach einem
  Fehler versucht er es nach einer Stunde erneut.
- **Jetzt starten** prüft sofort. Geladen wird das Archiv nur, wenn eplists.de ein neueres anbietet, sonst steht im Log
  *No new episodes available*.
- *Letzter Lauf* zählt seit dem Serverstart; nach jedem Start prüft der Server einmal. *Stand der Episodenliste* ist
  das Datum des zuletzt importierten Archivs.

Die Seite aktualisiert den Status alle 5 Sekunden.

## Export

- **EPG exportieren** lädt das komplette zusammengeführte EPG als `epg.data` im Format des VDR herunter.
- **Kanalzuordnung exportieren** lädt die aktuelle Zuordnung als `channelmap.conf` herunter. Abgelegt unter
  `/etc/extepg/channelmap.conf` dient sie als Sicherung, siehe README.

## Diagnose

Vorbereitete Abfragen zur Fehlersuche, etwa wenn eine Sendung nicht ergänzt wird oder eine Sendung an der falschen
Stelle steht. Die Abfragen lesen nur, ändern nichts und brechen nach 60 Sekunden ab. Angezeigt werden höchstens
1.000 Zeilen.

1. Oben die **Diagnose** wählen; darunter steht, was sie zeigt.
2. Die Felder ausfüllen, die die Diagnose braucht (mit * markiert, die anderen sind optional). Als **Kanal-ID** lässt
   sich ein Kanal aus der Liste wählen oder eine ID eintippen, z. B. `C-61441-10002-53326`. **Titel** sucht nach
   einem Teil des Titels, ohne Rücksicht auf Groß- und Kleinschreibung.
3. **Ausführen** (oder Enter). Unter *SQL-Abfrage* steht die Abfrage mit den eingesetzten Werten.

| Diagnose | Zeigt |
|---|---|
| Quellen eines Kanals | Zuordnungen des Kanals mit Anzahl und Zeitraum der XMLTV-Sendungen je Quelle, dazu VDR-EPG und zusammengeführtes EPG |
| Herkunft des zusammengeführten EPG | Zeilen je Kanal danach gruppiert, ob sie aus VDR, XMLTV oder einer Eplist stammen und ob sie ergänzt wurden |
| Ausstrahlungen eines Titels | alle Ausstrahlungen eines Titels mit Kurztexten, Staffel/Folge und Ergänzungsstatus |
| Zuordnung VDR zu XMLTV prüfen | je VDR-Sendung die XMLTV-Sendungen in der Nähe und welche Regel des Zusammenführens greift |
| Reine XMLTV-Sendungen im VDR-Zeitraum | XMLTV-Sendungen ohne VDR-Gegenstück in einem Zeitraum, für den der VDR schon EPG hat, mit den überlappenden VDR-Sendungen |
| Zeitraum eines Kanals | VDR-EPG, XMLTV-Sendungen und zusammengeführtes EPG eines Kanals in einem Zeitraum |
| Eplist-Einträge | Einträge der Episodenlisten zu einem Serientitel |
| VDRs | registrierte VDRs mit Plugin-Version, letztem Kontakt, Wake-on-LAN und Timern je Status |
| Timer | Timer mit Abgleichstatus und Timerzeilen |
| Serverstatus | Tabelle `status`, wartende Kanäle, letzte Migrationen, Datenbank |
| Tabellen und Schreiblast | Größe der Tabellen und Schreibvorgänge pro Stunde |
| Eigene Abfrage | beliebiges SQL, siehe unten |

**Eigene Abfrage:** Hier lässt sich beliebiges SQL eingeben, etwa eine Abfrage, die der Entwickler geschickt hat.
*Ausführen* oder Strg+Enter startet sie. Für sie gelten dieselben Grenzen wie oben, Daten ändern kann sie also nicht
(z. B. „cannot execute DELETE in a read-only transaction“). Erlaubt ist genau eine Anweisung; ein Semikolon am Ende
ist in Ordnung, danach darf aber nichts mehr folgen. Jede eigene Abfrage steht mit ihrem SQL im Server-Log.
Nach einer vordefinierten Diagnose übernimmt **Als eigene Abfrage bearbeiten** deren SQL mit den eingesetzten Werten
in das Eingabefeld, um sie abzuwandeln.

**Bericht für den Entwickler:** Jede Ausführung kommt mit Parametern, Abfrage und Ergebnis in den Bericht der
Sitzung (die letzten 20). **Bericht herunterladen** liefert ihn als Markdown-Datei mit Server- und
Datenbankversion; diese Datei kann man dem Entwickler schicken, etwa in einem Issue. Lange Texte sind darin auf
300 Zeichen gekürzt. **Bericht leeren** fängt neu an.

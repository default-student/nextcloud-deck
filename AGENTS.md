# Fork von Nextcloud Deck (default-student)

Dieses Repository ist ein Fork von `stefan-niedermann/nextcloud-deck`. Ein
GitHub-Workflow (`.github/workflows/fork-release.yml`) führt jeden neuen
Upstream-Versions-Tag automatisch zusammen und baut daraus einen Release. Das
klappt nur, solange der Fork Upstream-Code möglichst wenig anfasst.

## Sync und Serverkommunikation nicht ändern

Sync-Logik und Serverkommunikation bleiben genau wie bei Upstream. Nur ändern,
wenn der Nutzer das ausdrücklich verlangt, und dann die Datei in
`.github/server-compat-allowlist` mit Begründung eintragen.

Gemeint sind:

- `app/src/main/java/it/niedermann/nextcloud/deck/remote/` (komplett, auch
  `SyncWorker`)
- `repository/SyncRepository.java`, `repository/FullSynchronization.java`
- `model/` außer `model/internal/` (Daten, die mit dem Server ausgetauscht werden)
- `database/DeckDatabase.java`, `database/migration/`, `app/schemas/`

Warum:

- Der Fork muss mit jedem Server funktionieren, den Upstream unterstützt.
  Fork-Funktionen sind reine Client-Funktionen.
- Upstream ändert genau diese Dateien oft (Race-Fixes im Sync). Eigene
  Änderungen dort führen zu Merge-Konflikten, und dann bleibt der automatische
  Release stehen. So geschehen mit 1.28.0: Ein eigener Sync-Fix und Debug-Logs
  blockierten den Release eine Woche lang.
- Einen Sync-Fehler meldet man besser Upstream, statt ihn im Fork zu flicken.

Der Workflow prüft das vor jedem Build (`.github/scripts/check_server_compat.sh`)
und bricht bei unerlaubten Änderungen ab.

## Fork-Funktionen konfliktarm einbauen

- Neue Logik in eigene Klassen legen (zum Beispiel `reminders/`,
  `ui/card/DuplicateCardFinder.java`). In Upstream-Dateien nur einzelne Aufrufe
  einfügen, möglichst an Stellen, die Upstream selten ändert.
- Eigene Texte, Einstellungsschlüssel und Styles in `res/values*/*_fork.xml`,
  nie in `strings.xml`, `setup.xml` oder `styles.xml`. Upstreams
  Übersetzungs-Bot ändert diese Dateien laufend.
- Persistente Fork-Funktionen in `.github/fork-release-features.md` aufführen.

## Konflikt mit einem Upstream-Tag lösen

Die Anleitung steht in der Fehlermeldung des Workflow-Laufs, der den
Marker-Branch `sync-conflict/<tag>` angelegt hat. Kurz: Tag mergen,
`.github/workflows` aus dem Fork behalten, in den oben genannten Dateien die
Upstream-Fassung nehmen, mit `[skip ci]` committen, pushen, Marker-Branch
löschen, Workflow von Hand starten.

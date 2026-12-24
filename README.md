# Kisten-Tracker

Inoffizielle Fabric-Mod für Minecraft 26.3. Zählt auf RandyMC die Warzone-Kisten, die du geöffnet hast.

## JAR bauen

**Mit GitHub:** Den gesamten Inhalt dieses Ordners (auch `.github`) in ein neues Repository hochladen. Unter *Actions* den Lauf `build` öffnen und `kistentracker-jar` herunterladen. In der ZIP liegt `kistentracker-1.0.0.jar`.

**Am PC:** Java 25 und Gradle 9.8.2 installieren, hier `gradle build` ausführen. Die JAR liegt in `build/libs`.

## Befehle

- `/kistentracker` zeigt alle Zahlen
- `/kistentracker hud` schaltet die Anzeige an oder aus
- `/kistentracker position <x> <y>` verschiebt die Anzeige
- `/kistentracker welt nur-diese` zählt nur in der aktuellen Welt
- `/kistentracker welt alle` hebt das wieder auf
- `/kistentracker reset bestaetigen` löscht den Zählerstand

Der Stand liegt in `config/kistentracker.json`.
